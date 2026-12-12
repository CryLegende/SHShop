package org.Cry_Legende.sHShop.donnees;

import org.bukkit.configuration.ConfigurationSection;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Le fil de la base. Une transaction (n'importe quel fil) entre dans une file en mémoire ; ce seul fil la vide toutes les
 * quelques secondes, additionne les totaux par jour, joueur, article et canal, et écrit le tout en une transaction SQL.
 * Rien n'attend la base sur un fil de jeu. Base injoignable : tout attend en mémoire et repart au retour de la base ;
 * l'ouverture est retentée chaque minute. Les commandes du staff et le cours du marché passent aussi par ce fil.
 */
public final class Journal {

    public enum Type {
        VENTE("vente"), ACHAT("achat"), RACHAT("rachat");

        public final String code;

        Type(String code) {
            this.code = code;
        }
    }

    /**
     * Une transaction : jour (epochDay au fuseau du serveur), montant touché ou payé, brut (vente, avant barème).
     * {@code detaille} : écrite aussi au journal détaillé (transactions faites dans la boutique).
     */
    public record Mouvement(long quand, long jour, UUID uuid, String nom, Type type, String canal, String article, String materiau,
                            int quantite, double montant, double brut, boolean detaille) {
    }

    public record CleJour(long jour, UUID uuid, String article, String canal) {
    }

    /** Une requête faite sur le fil de la base. */
    public interface Requete<T> {
        T executer(Base base) throws SQLException;
    }

    private static final int LIGNES_MAX = 200_000;

    private final Logger log;
    private final ConfigurationSection reglage;
    private final boolean actif;
    private final ConcurrentLinkedQueue<Mouvement> entrants = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService fil = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "SHShop-base");
        t.setDaemon(true);
        return t;
    });
    // seulement sur le fil de la base
    private final Map<CleJour, double[]> attente = new HashMap<>();
    private final List<Mouvement> lignes = new ArrayList<>();
    private Base base;
    private long derniereAlerte;
    private boolean perteSignalee;
    private int echecs;
    private volatile boolean disponible;

    public Journal(Logger log, ConfigurationSection reglage, boolean actif) {
        this.log = log;
        this.reglage = reglage;
        this.actif = actif;
    }

    /** Ouvre la base sur son fil (puis {@code apresOuverture} sur ce même fil) et lance les écritures. */
    public void demarrer(int ecritureSecondes, TacheBase apresOuverture) {
        if (!actif) {
            log.info("Base de données coupée (base-de-donnees.actif) : rien n'est écrit.");
        } else {
            fil.execute(() -> ouvrir(apresOuverture));
        }
        fil.scheduleWithFixedDelay(() -> garder(this::ecrire), ecritureSecondes, ecritureSecondes, TimeUnit.SECONDS);
    }

    private void ouvrir(TacheBase apresOuverture) {
        Base b = null;
        try {
            b = new Base(reglage);
            b.creerTables();
            base = b;
            disponible = true;
            log.info("Base de données ouverte.");
        } catch (SQLException | RuntimeException e) {
            if (b != null) {
                b.fermer();
            }
            log.log(Level.SEVERE, "Base de données injoignable (" + e.getMessage() + ") : nouvel essai dans une minute, les"
                    + " transactions attendent en mémoire.");
            fil.schedule(() -> ouvrir(apresOuverture), 60, TimeUnit.SECONDS);
            return;
        }
        lancer("Ouverture de la base", apresOuverture);
    }

    /** Une tâche qui lance une exception n'est plus jamais relancée par l'ordonnanceur : elle est donc gardée ici. */
    private void garder(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            log.log(Level.WARNING, "Fil de la base : " + e, e);
        }
    }

    /** Une transaction, depuis n'importe quel fil. */
    public void noter(Mouvement m) {
        if (!actif) {
            return;
        }
        entrants.offer(m);
    }

    /** La base est ouverte. */
    public boolean disponible() {
        return disponible;
    }

    /** Transactions reçues pas encore triées (lecture rare : la file est parcourue). */
    public int enAttente() {
        return entrants.size();
    }

    private void trier() {
        Mouvement m;
        while ((m = entrants.poll()) != null) {
            double[] v = attente.computeIfAbsent(new CleJour(m.jour(), m.uuid(), m.article(), m.canal()), k -> new double[5]);
            if (m.type() == Type.VENTE) {
                v[0] += m.quantite();
                v[1] += m.montant();
                v[2] += m.brut();
            } else {
                v[3] += m.quantite();
                v[4] += m.montant();
            }
            if (m.detaille()) {
                lignes.add(m);
            }
        }
        if (lignes.size() > LIGNES_MAX) {
            lignes.subList(0, lignes.size() - LIGNES_MAX).clear();
            if (!perteSignalee) {
                perteSignalee = true;
                log.severe("Base injoignable depuis longtemps : les plus anciennes lignes du journal détaillé sont oubliées"
                        + " (les totaux par jour sont gardés).");
            }
        }
    }

    private void ecrire() {
        trier();
        if (base == null || (attente.isEmpty() && lignes.isEmpty())) {
            return;
        }
        try {
            base.ecrire(attente, lignes);
            attente.clear();
            lignes.clear();
            perteSignalee = false;
            echecs = 0;
        } catch (SQLException | RuntimeException e) {
            echecs++;
            long maintenant = System.currentTimeMillis();
            if (maintenant - derniereAlerte > 300_000) {
                derniereAlerte = maintenant;
                log.log(Level.WARNING, "Écriture en base impossible, nouvel essai à la prochaine écriture : " + e.getMessage());
            }
            if (echecs >= 3) {
                echecs = 0;
                unParUn();
            }
        }
    }

    /**
     * Après plusieurs échecs de suite, chaque total et chaque ligne est écrit seul : ce que la base refuse encore (valeur
     * invalide) est écarté avec une ligne dans la console, le reste passe. Rien n'est écarté si la base ne répond pas.
     */
    private void unParUn() {
        if (!base.joignable()) {
            return;
        }
        int ecartes = 0;
        for (var it = attente.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            try {
                base.ecrire(Map.of(e.getKey(), e.getValue()), List.of());
            } catch (SQLException | RuntimeException ex) {
                ecartes++;
                log.severe("Total refusé par la base, écarté : " + e.getKey() + " " + java.util.Arrays.toString(e.getValue()) + " (" + ex.getMessage() + ")");
            }
            it.remove();
        }
        for (Mouvement m : lignes) {
            try {
                base.ecrire(Map.of(), List.of(m));
            } catch (SQLException | RuntimeException ex) {
                ecartes++;
                log.severe("Ligne du journal refusée par la base, écartée : " + m + " (" + ex.getMessage() + ")");
            }
        }
        lignes.clear();
        if (ecartes > 0) {
            log.warning(ecartes + " écriture(s) refusée(s) par la base écartée(s), les autres sont passées.");
        }
    }

    /** Une requête sur le fil de la base ; échoue si la base n'est pas ouverte. */
    public <T> CompletableFuture<T> demander(Requete<T> requete) {
        CompletableFuture<T> f = new CompletableFuture<>();
        try {
            fil.execute(() -> {
                if (base == null) {
                    f.completeExceptionally(new SQLException("base non ouverte"));
                    return;
                }
                try {
                    f.complete(requete.executer(base));
                } catch (SQLException | RuntimeException e) {
                    f.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) {
            f.completeExceptionally(e);
        }
        return f;
    }

    /** Une tâche qui a besoin de la base, sur son fil. */
    public interface TacheBase {
        void executer(Base base) throws SQLException;
    }

    /** Une tâche régulière avec la base (cours du marché, purge), sautée tant que la base n'est pas ouverte. */
    public void planifierAvecBase(String nom, TacheBase tache, long delai, long periode, TimeUnit unite) {
        planifier(() -> lancer(nom, tache), delai, periode, unite);
    }

    /** Une tâche unique avec la base, sautée si elle n'est pas ouverte. */
    public void executerAvecBase(String nom, TacheBase tache) {
        executer(() -> lancer(nom, tache));
    }

    private void lancer(String nom, TacheBase tache) {
        if (base == null) {
            return;
        }
        try {
            tache.executer(base);
        } catch (SQLException e) {
            log.warning(nom + " : base injoignable (" + e.getMessage() + ")");
        }
    }

    /** Une tâche régulière sur le fil de la base (cours du marché, purge). */
    public void planifier(Runnable tache, long delai, long periode, TimeUnit unite) {
        fil.scheduleWithFixedDelay(() -> garder(tache), delai, periode, unite);
    }

    /** Une tâche unique sur le fil de la base. */
    public void executer(Runnable tache) {
        try {
            fil.execute(() -> garder(tache));
        } catch (RuntimeException e) {
            log.warning("Fil de la base arrêté : tâche ignorée");
        }
    }

    /** Arrêt : dernière écriture (10 s au plus), puis fermeture. */
    public void arreter() {
        try {
            fil.submit(() -> garder(this::ecrire)).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warning("Dernière écriture en base non terminée : " + e);
        }
        fil.shutdownNow();
        try {
            fil.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (base != null) {
            base.fermer();
        }
        disponible = false;
    }
}
