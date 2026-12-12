package org.Cry_Legende.sHShop.donnees;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ventes récentes de chaque joueur, rachetables pendant {@code rachat.duree-minutes} à compter de chaque vente : une entrée
 * par objet identique ({@code isSimilar}), faite de lots datés qui expirent chacun à leur heure (voir {@link LotsRachat}).
 * Les objets de {@code rachat.ignores} ne sont pas gardés ; au-delà de {@code rachat.entrees-max} entrées, celle qui a le
 * moins rapporté part. La liste d'un joueur n'est lue et modifiée que sous son propre verrou (les ventes arrivent de
 * plusieurs fils). Un fichier par joueur dans donnees/rachats/, écrit seulement quand ses ventes ont changé.
 */
public final class Rachats {

    /** Une vente faite moins d'une minute après la précédente du même objet rejoint son lot. */
    private static final long FUSION_MS = 60_000L;

    private static final class Entree {
        final String id;
        final ItemStack modele;
        final LotsRachat lots = new LotsRachat();

        Entree(String id, ItemStack modele) {
            this.id = id;
            this.modele = modele;
        }
    }

    /** Copie figée d'une entrée pour l'affichage : quantité et prix touché rachetables, et ceux de la première pile. */
    public record Vue(String id, ItemStack modele, long quantite, double prix, long pile, double prixPile, long vendu, long expire) {
    }

    /** Lot retiré pour un rachat : quantité, ce qu'elle avait rapporté, et les morceaux de lots (pour les remettre). */
    public record Pris(String id, ItemStack modele, long quantite, double recu, List<LotsRachat.Lot> morceaux) {
    }

    private final File dossier;
    private final Logger log;
    private final Map<UUID, List<Entree>> joueurs = new ConcurrentHashMap<>();
    private final Set<UUID> modifies = ConcurrentHashMap.newKeySet();
    private volatile long dureeMs = 3_600_000L;
    private volatile int maximum = 45;
    private volatile Set<Material> ignores = Set.of();

    public Rachats(File donnees, Logger log) {
        this.dossier = new File(donnees, "rachats");
        this.log = log;
    }

    public void regler(int minutes, int entreesMax, Set<Material> objetsIgnores) {
        dureeMs = minutes * 60_000L;
        maximum = entreesMax;
        ignores = objetsIgnores;
    }

    /**
     * Prix d'un rachat : ce que la vente a rapporté, ou ce que ces objets rapporteraient maintenant s'ils valent plus
     * (évènement, cours du marché) ; racheter puis revendre ne rapporte jamais rien.
     */
    public static double cout(double recu, double valeurActuelle) {
        return Math.max(recu, valeurActuelle);
    }

    /** Un joueur vient de vendre {@code quantite} objets comme {@code modele} pour {@code prix} (ce qu'il a touché). */
    public void ajouter(UUID joueur, ItemStack modele, long quantite, double prix) {
        if (quantite <= 0 || prix < 0 || ignores.contains(modele.getType())) {
            return;
        }
        long maintenant = System.currentTimeMillis();
        joueurs.compute(joueur, (k, liste) -> {
            List<Entree> l = liste != null ? liste : new ArrayList<>();
            synchronized (l) {
                Entree meme = null;
                for (Entree e : l) {
                    if (e.modele.isSimilar(modele)) {
                        meme = e;
                        break;
                    }
                }
                if (meme == null) {
                    meme = new Entree(UUID.randomUUID().toString(), modele.asOne());
                    l.add(meme);
                }
                meme.lots.ajouter(quantite, prix, maintenant, dureeMs, FUSION_MS);
                while (l.size() > maximum) {
                    l.remove(l.stream().min(Comparator.comparingDouble((Entree e) -> e.lots.prix(maintenant))
                            .thenComparingLong(e -> e.lots.vendu(maintenant))).orElseThrow());
                }
            }
            return l;
        });
        modifies.add(joueur);
    }

    /** Entrées encore rachetables d'un joueur, de la vente la plus récente à la plus ancienne. */
    public List<Vue> liste(UUID joueur) {
        List<Entree> l = joueurs.get(joueur);
        if (l == null) {
            return List.of();
        }
        long maintenant = System.currentTimeMillis();
        List<Vue> out = new ArrayList<>();
        synchronized (l) {
            for (Entree e : l) {
                long q = e.lots.quantite(maintenant);
                if (q <= 0) {
                    continue;
                }
                long pile = Math.min(q, Math.max(1, e.modele.getMaxStackSize()));
                out.add(new Vue(e.id, e.modele, q, Math.round(e.lots.prix(maintenant) * 100.0) / 100.0, pile,
                        e.lots.recuPour(pile, maintenant), e.lots.vendu(maintenant), e.lots.expire(maintenant)));
            }
        }
        out.sort(Comparator.comparingLong(Vue::vendu).reversed().thenComparing(Vue::id));
        return out;
    }

    /** Ce qu'ont rapporté les {@code n} plus anciens objets encore rachetables d'une entrée, ou -1 si elle n'existe plus. */
    public double recuPour(UUID joueur, String id, long n) {
        List<Entree> l = joueurs.get(joueur);
        if (l == null) {
            return -1;
        }
        long maintenant = System.currentTimeMillis();
        synchronized (l) {
            for (Entree e : l) {
                if (e.id.equals(id)) {
                    return e.lots.recuPour(n, maintenant);
                }
            }
        }
        return -1;
    }

    /**
     * Retire {@code n} objets d'une entrée (moins s'il en reste moins), des plus anciens lots aux plus récents. Null si
     * l'entrée n'existe plus ou n'a plus rien de rachetable : un double clic ne rachète jamais deux fois le même lot.
     */
    public Pris prendre(UUID joueur, String id, long n) {
        List<Entree> l = joueurs.get(joueur);
        if (l == null || n <= 0) {
            return null;
        }
        long maintenant = System.currentTimeMillis();
        synchronized (l) {
            for (Entree e : l) {
                if (!e.id.equals(id)) {
                    continue;
                }
                List<LotsRachat.Lot> morceaux = e.lots.prendre(n, maintenant);
                if (morceaux.isEmpty()) {
                    return null;
                }
                long q = 0;
                double recu = 0;
                for (LotsRachat.Lot m : morceaux) {
                    q += m.quantite;
                    recu += m.prix;
                }
                if (e.lots.vide()) {
                    l.remove(e);
                }
                modifies.add(joueur);
                return new Pris(e.id, e.modele, q, Math.round(recu * 100.0) / 100.0, morceaux);
            }
        }
        return null;
    }

    /** Rachat qui n'a pas pu se faire : les morceaux reviennent à leur entrée, avec leurs heures d'origine. */
    public void rendre(UUID joueur, Pris p) {
        joueurs.compute(joueur, (k, liste) -> {
            List<Entree> l = liste != null ? liste : new ArrayList<>();
            synchronized (l) {
                Entree meme = null;
                for (Entree e : l) {
                    if (e.id.equals(p.id())) {
                        meme = e;
                        break;
                    }
                }
                if (meme == null) {
                    meme = new Entree(p.id(), p.modele());
                    l.add(meme);
                }
                meme.lots.remettre(p.morceaux());
            }
            return l;
        });
        modifies.add(joueur);
    }

    /** Retire les lots expirés (tâche régulière). */
    public void purger() {
        long maintenant = System.currentTimeMillis();
        for (UUID j : new ArrayList<>(joueurs.keySet())) {
            joueurs.computeIfPresent(j, (k, l) -> {
                synchronized (l) {
                    boolean change = false;
                    for (Entree e : l) {
                        change |= e.lots.purger(maintenant);
                    }
                    change |= l.removeIf(e -> e.lots.vide());
                    if (change) {
                        modifies.add(j);
                    }
                    return l.isEmpty() ? null : l;
                }
            });
        }
    }

    // ------------------------------------------------------------------ fichiers

    public void charger() {
        joueurs.clear();
        File[] fichiers = dossier.listFiles((d, n) -> n.endsWith(".yml"));
        if (fichiers == null) {
            return;
        }
        long maintenant = System.currentTimeMillis();
        int n = 0;
        for (File f : fichiers) {
            UUID joueur;
            try {
                joueur = UUID.fromString(f.getName().substring(0, f.getName().length() - 4));
            } catch (IllegalArgumentException e) {
                continue;
            }
            YamlConfiguration y = Stockage.lire(f, log);
            if (y == null) {
                continue;
            }
            List<Entree> l = new ArrayList<>();
            for (Map<?, ?> m : y.getMapList("entrees")) {
                try {
                    Entree e = new Entree(String.valueOf(m.get("id")),
                            ItemStack.deserializeBytes(Base64.getDecoder().decode(String.valueOf(m.get("objet")))).asOne());
                    if (m.get("lots") instanceof List<?> lots) {
                        List<LotsRachat.Lot> lus = new ArrayList<>();
                        for (Object o : lots) {
                            if (o instanceof Map<?, ?> lm && lm.get("quantite") instanceof Number q && lm.get("prix") instanceof Number p
                                    && lm.get("vendu") instanceof Number v && lm.get("expire") instanceof Number x && x.longValue() > maintenant) {
                                lus.add(new LotsRachat.Lot(q.longValue(), p.doubleValue(), v.longValue(), x.longValue()));
                            }
                        }
                        e.lots.remettre(lus);
                    }
                    if (!e.lots.vide()) {
                        l.add(e);
                        n++;
                    }
                } catch (RuntimeException ex) {
                    log.log(Level.WARNING, "Rachat illisible ignoré (" + f.getName() + ")", ex);
                }
            }
            if (!l.isEmpty()) {
                joueurs.put(joueur, l);
            } else if (!f.delete()) {
                log.fine(f.getName() + " non effacé");
            }
        }
        if (n > 0) {
            log.info(n + " vente(s) rachetable(s) reprise(s).");
        }
    }

    /** Écrit les fichiers des joueurs dont les ventes ont changé (hors du fil du serveur, ou à l'arrêt). */
    public void sauvegarder() {
        for (UUID j : new ArrayList<>(modifies)) {
            sauvegarder(j);
        }
    }

    /** Écrit (ou efface) le fichier d'un joueur s'il a changé : à sa déconnexion, et par la tâche régulière. */
    public synchronized void sauvegarder(UUID joueur) {
        if (!modifies.remove(joueur)) {
            return;
        }
        File f = new File(dossier, joueur + ".yml");
        List<Entree> l = joueurs.get(joueur);
        List<Map<String, Object>> lignes = new ArrayList<>();
        if (l != null) {
            synchronized (l) {
                for (Entree e : l) {
                    List<Map<String, Object>> lots = new ArrayList<>();
                    for (LotsRachat.Lot lot : e.lots.lots()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("quantite", lot.quantite);
                        m.put("prix", lot.prix);
                        m.put("vendu", lot.vendu);
                        m.put("expire", lot.expire);
                        lots.add(m);
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.id);
                    m.put("objet", Base64.getEncoder().encodeToString(e.modele.serializeAsBytes()));
                    m.put("lots", lots);
                    lignes.add(m);
                }
            }
        }
        if (lignes.isEmpty()) {
            if (f.exists() && !f.delete()) {
                modifies.add(joueur);
            }
            return;
        }
        YamlConfiguration y = new YamlConfiguration();
        y.set("entrees", lignes);
        if (!Stockage.ecrire(f, y, log)) {
            modifies.add(joueur);
        }
    }
}
