package org.Cry_Legende.sHShop.donnees;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Classement des articles les plus vendus depuis le début (quantité, puis montant), par clé d'article
 * {@code <categorie>:<id>}. Gardé dans donnees/classement.yml ; la liste triée est refaite au plus une fois par seconde,
 * seulement après une vente (les placeholders la demandent très souvent).
 */
public final class Classement {

    /** Une ligne : clé de l'article, matériau (pour son nom), quantité et montant vendus. */
    public record Entree(String cle, Material materiau, long quantite, double montant) {
    }

    private static final class Total {
        final Material materiau;
        long quantite;
        double montant;

        Total(Material materiau) {
            this.materiau = materiau;
        }
    }

    private final File fichier;
    private final Logger log;
    private final Map<String, Total> totaux = new ConcurrentHashMap<>();
    private final AtomicBoolean modifie = new AtomicBoolean();
    private volatile boolean aTrier = true;
    private volatile long trieA;
    private volatile List<Entree> trie = List.of();

    public Classement(File dossier, Logger log) {
        this.fichier = new File(dossier, "classement.yml");
        this.log = log;
    }

    public void ajouter(String cle, Material materiau, long quantite, double montant) {
        if (quantite <= 0) {
            return;
        }
        totaux.compute(cle, (k, t) -> {
            Total n = t != null ? t : new Total(materiau);
            synchronized (n) {
                n.quantite += quantite;
                n.montant += montant;
            }
            return n;
        });
        modifie.set(true);
        aTrier = true;
    }

    /** Une vente comptée puis annulée (paiement de l'appelant refusé) : retirée, sans descendre sous zéro. */
    public void retirer(String cle, long quantite, double montant) {
        totaux.computeIfPresent(cle, (k, t) -> {
            synchronized (t) {
                t.quantite = Math.max(0, t.quantite - quantite);
                t.montant = Math.max(0, t.montant - montant);
            }
            return t;
        });
        modifie.set(true);
        aTrier = true;
    }

    /** Le classement trié (du plus vendu au moins vendu), au plus {@code taille} lignes. */
    public List<Entree> top(int taille) {
        long maintenant = System.currentTimeMillis();
        if (aTrier && maintenant - trieA >= 1000) {
            synchronized (this) {
                if (aTrier) {
                    aTrier = false;
                    trieA = maintenant;
                    List<Entree> l = new ArrayList<>(totaux.size());
                    totaux.forEach((k, t) -> {
                        synchronized (t) {
                            l.add(new Entree(k, t.materiau, t.quantite, t.montant));
                        }
                    });
                    l.sort(Comparator.comparingLong(Entree::quantite).reversed().thenComparing(Comparator.comparingDouble(Entree::montant).reversed()));
                    trie = List.copyOf(l.size() > 100 ? l.subList(0, 100) : l);
                }
            }
        }
        List<Entree> t = trie;
        return t.size() > taille ? t.subList(0, taille) : t;
    }

    public boolean vide() {
        return totaux.isEmpty();
    }

    public void charger() {
        totaux.clear();
        YamlConfiguration y = Stockage.lire(fichier, log);
        if (y != null) {
            for (Map<?, ?> m : y.getMapList("classement")) {
                Material mat = m.get("materiau") instanceof String s ? Material.matchMaterial(s) : null;
                if (!(m.get("article") instanceof String cle) || mat == null) {
                    continue;
                }
                Total t = new Total(mat);
                t.quantite = m.get("quantite") instanceof Number n ? n.longValue() : 0;
                t.montant = m.get("montant") instanceof Number n ? n.doubleValue() : 0;
                totaux.put(cle, t);
            }
        }
        aTrier = true;
        trieA = 0;
    }

    /**
     * Reprise unique d'un classement par matériau (« STONE: {quantite: n, montant: m} »), pris seulement si le classement
     * est vide ; {@code article} donne la clé de l'article d'un matériau (null : la clé « reprise:<matériau> »).
     */
    public int reprendre(File reprise, Function<Material, String> article) {
        if (!reprise.isFile()) {
            return -1;
        }
        if (!totaux.isEmpty()) {
            log.warning(reprise.getPath() + " ignoré : le classement n'est pas vide");
            return -1;
        }
        YamlConfiguration y = Stockage.lire(reprise, log);
        if (y == null) {
            return -1;
        }
        int n = 0;
        for (String nom : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(nom);
            Material m = Material.matchMaterial(nom);
            if (s == null || m == null) {
                log.warning(reprise.getName() + " : ligne ignorée « " + nom + " »");
                continue;
            }
            String cle = article.apply(m);
            ajouter(cle != null ? cle : "reprise:" + m.name().toLowerCase(Locale.ROOT), m, s.getLong("quantite"), s.getDouble("montant"));
            n++;
        }
        if (sauvegarder()) {
            Stockage.marquerImporte(reprise, log);
        }
        return n;
    }

    /** Écrit le fichier s'il a changé (hors du fil du serveur ou à l'arrêt). */
    public synchronized boolean sauvegarder() {
        if (!modifie.getAndSet(false)) {
            return true;
        }
        List<Map<String, Object>> lignes = new ArrayList<>();
        totaux.forEach((k, t) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            synchronized (t) {
                m.put("article", k);
                m.put("materiau", t.materiau.name());
                m.put("quantite", t.quantite);
                m.put("montant", Math.round(t.montant * 100.0) / 100.0);
            }
            lignes.add(m);
        });
        YamlConfiguration y = new YamlConfiguration();
        y.set("classement", lignes);
        if (!Stockage.ecrire(fichier, y, log)) {
            modifie.set(true);
            return false;
        }
        return true;
    }
}
