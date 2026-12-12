package org.Cry_Legende.sHShop.donnees;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ventes récentes de chaque joueur, rachetables au prix touché pendant {@code rachat.duree-minutes}. Les ventes d'un même
 * objet ({@code isSimilar}) s'additionnent dans une seule entrée ; les objets de {@code rachat.ignores} ne sont pas
 * gardés ; au-delà de {@code rachat.entrees-max} entrées, la moins chère part. La liste d'un joueur n'est lue et modifiée
 * que sous son propre verrou (les ventes arrivent de plusieurs fils). Fichier donnees/rachats.yml.
 */
public final class Rachats {

    /** Objets vendus d'un même genre ; modifiée seulement sous le verrou de la liste du joueur. */
    private static final class Entree {
        final String id;
        final ItemStack modele;
        int quantite;
        double prix;
        long vendu;
        long expire;

        Entree(String id, ItemStack modele, int quantite, double prix, long vendu, long expire) {
            this.id = id;
            this.modele = modele;
            this.quantite = quantite;
            this.prix = prix;
            this.vendu = vendu;
            this.expire = expire;
        }

        /** Prix de {@code n} objets : leur part, au centime ; le dernier lot paie exactement ce qui reste. */
        double prixDe(int n) {
            if (n >= quantite) {
                return prix;
            }
            return Math.round(prix * n / quantite * 100.0) / 100.0;
        }

        Vue vue() {
            return new Vue(id, modele, quantite, prix, vendu, expire);
        }
    }

    /** Copie figée d'une entrée, pour l'affichage. */
    public record Vue(String id, ItemStack modele, int quantite, double prix, long vendu, long expire) {
        public double prixDe(int n) {
            if (n >= quantite) {
                return prix;
            }
            return Math.round(prix * n / quantite * 100.0) / 100.0;
        }
    }

    /** Lot retiré d'une entrée pour un rachat. */
    public record Pris(String id, ItemStack modele, int quantite, double cout, long vendu, long expire) {
    }

    private final File fichier;
    private final Logger log;
    private final Map<UUID, List<Entree>> joueurs = new ConcurrentHashMap<>();
    private final AtomicBoolean modifie = new AtomicBoolean();
    private volatile long dureeMs = 3_600_000L;
    private volatile int maximum = 45;
    private volatile Set<Material> ignores = Set.of();

    public Rachats(File dossier, Logger log) {
        this.fichier = new File(dossier, "rachats.yml");
        this.log = log;
    }

    public void regler(int minutes, int entreesMax, Set<Material> objetsIgnores) {
        dureeMs = minutes * 60_000L;
        maximum = entreesMax;
        ignores = objetsIgnores;
    }

    /** Un joueur vient de vendre {@code quantite} objets comme {@code modele} (quantité 1) pour {@code prix}. */
    public void ajouter(UUID joueur, ItemStack modele, int quantite, double prix) {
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
                if (meme != null) {
                    meme.quantite += quantite;
                    meme.prix += prix;
                    meme.vendu = maintenant;
                    meme.expire = maintenant + dureeMs;
                } else {
                    l.add(new Entree(UUID.randomUUID().toString(), modele.asOne(), quantite, prix, maintenant, maintenant + dureeMs));
                    while (l.size() > maximum) {
                        l.remove(l.stream().min(Comparator.comparingDouble((Entree e) -> e.prix).thenComparingLong(e -> e.vendu)).orElseThrow());
                    }
                }
            }
            return l;
        });
        modifie.set(true);
    }

    /** Entrées encore valables d'un joueur, de la vente la plus récente à la plus ancienne. */
    public List<Vue> liste(UUID joueur) {
        List<Entree> l = joueurs.get(joueur);
        if (l == null) {
            return List.of();
        }
        long maintenant = System.currentTimeMillis();
        List<Vue> out = new ArrayList<>();
        synchronized (l) {
            for (Entree e : l) {
                if (e.expire > maintenant) {
                    out.add(e.vue());
                }
            }
        }
        out.sort(Comparator.comparingLong(Vue::vendu).reversed().thenComparing(Vue::id));
        return out;
    }

    /**
     * Retire {@code n} objets d'une entrée (moins s'il en reste moins) et leur part du prix. Null si l'entrée n'existe plus
     * ou a expiré : un double clic ne rachète jamais deux fois le même lot.
     */
    public Pris prendre(UUID joueur, String id, int n) {
        List<Entree> l = joueurs.get(joueur);
        if (l == null || n <= 0) {
            return null;
        }
        long maintenant = System.currentTimeMillis();
        synchronized (l) {
            Iterator<Entree> it = l.iterator();
            while (it.hasNext()) {
                Entree e = it.next();
                if (!e.id.equals(id)) {
                    continue;
                }
                if (e.expire <= maintenant) {
                    return null;
                }
                int pris = Math.min(n, e.quantite);
                double cout = e.prixDe(pris);
                e.quantite -= pris;
                e.prix = Math.max(0.0, e.prix - cout);
                if (e.quantite <= 0) {
                    it.remove();
                }
                modifie.set(true);
                return new Pris(e.id, e.modele, pris, cout, e.vendu, e.expire);
            }
        }
        return null;
    }

    /** Rachat qui n'a pas pu se faire : le lot revient à son entrée, tel quel. */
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
                if (meme != null) {
                    meme.quantite += p.quantite();
                    meme.prix += p.cout();
                } else {
                    l.add(new Entree(p.id(), p.modele(), p.quantite(), p.cout(), p.vendu(), p.expire()));
                }
            }
            return l;
        });
        modifie.set(true);
    }

    /** Retire les entrées expirées (tâche régulière). */
    public void purger() {
        long maintenant = System.currentTimeMillis();
        for (UUID j : new ArrayList<>(joueurs.keySet())) {
            joueurs.computeIfPresent(j, (k, l) -> {
                synchronized (l) {
                    if (l.removeIf(e -> e.expire <= maintenant)) {
                        modifie.set(true);
                    }
                    return l.isEmpty() ? null : l;
                }
            });
        }
    }

    public void charger() {
        joueurs.clear();
        YamlConfiguration y = Stockage.lire(fichier, log);
        if (y == null) {
            return;
        }
        long maintenant = System.currentTimeMillis();
        int n = 0;
        for (String cle : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(cle);
            UUID joueur;
            try {
                joueur = UUID.fromString(cle);
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (s == null) {
                continue;
            }
            List<Entree> l = new ArrayList<>();
            for (String id : s.getKeys(false)) {
                ConfigurationSection r = s.getConfigurationSection(id);
                if (r == null || r.getLong("expire") <= maintenant) {
                    continue;
                }
                try {
                    ItemStack modele = ItemStack.deserializeBytes(Base64.getDecoder().decode(r.getString("objet", "")));
                    l.add(new Entree(id, modele.asOne(), r.getInt("quantite"), r.getDouble("prix"), r.getLong("vendu"), r.getLong("expire")));
                    n++;
                } catch (RuntimeException e) {
                    log.log(Level.WARNING, "Rachat illisible ignoré (" + cle + " / " + id + ")", e);
                }
            }
            if (!l.isEmpty()) {
                joueurs.put(joueur, l);
            }
        }
        if (n > 0) {
            log.info(n + " vente(s) rachetable(s) reprise(s).");
        }
    }

    /** Écrit le fichier s'il a changé (hors du fil du serveur ou à l'arrêt). */
    public synchronized void sauvegarder() {
        if (!modifie.getAndSet(false)) {
            return;
        }
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, List<Entree>> j : joueurs.entrySet()) {
            List<Vue> vues = new ArrayList<>();
            synchronized (j.getValue()) {
                for (Entree e : j.getValue()) {
                    vues.add(e.vue());
                }
            }
            for (Vue v : vues) {
                String base = j.getKey() + "." + v.id();
                y.set(base + ".objet", Base64.getEncoder().encodeToString(v.modele().serializeAsBytes()));
                y.set(base + ".quantite", v.quantite());
                y.set(base + ".prix", v.prix());
                y.set(base + ".vendu", v.vendu());
                y.set(base + ".expire", v.expire());
            }
        }
        if (!Stockage.ecrire(fichier, y, log)) {
            modifie.set(true);
        }
    }
}
