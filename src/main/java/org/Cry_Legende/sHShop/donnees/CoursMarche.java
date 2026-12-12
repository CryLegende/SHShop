package org.Cry_Legende.sHShop.donnees;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Le cours du marché de chaque article (clé {@code <categorie>:<id>} → indice), tel que le dernier recalcul l'a laissé,
 * avec ce qui l'a donné (vendeurs récents, habituels, cible). Gardé dans donnees/marche.yml : le cours reprend où il était
 * après un redémarrage.
 */
public final class CoursMarche {

    /** Vendeurs par jour récents et habituels, et indice visé, au dernier recalcul. */
    public record Detail(double recents, double reference, double cible) {
    }

    private final File fichier;
    private final Logger log;
    private volatile Map<String, Double> indices = Map.of();
    private volatile Map<String, Detail> details = Map.of();
    private volatile long maj;

    public CoursMarche(File dossier, Logger log) {
        this.fichier = new File(dossier, "marche.yml");
        this.log = log;
    }

    public Map<String, Double> indices() {
        return indices;
    }

    public Detail detail(String cle) {
        return details.get(cle);
    }

    public Map<String, Detail> details() {
        return details;
    }

    /** Instant du dernier recalcul (ms), 0 s'il n'y en a jamais eu. */
    public long maj() {
        return maj;
    }

    public void publier(Map<String, Double> nouveaux, Map<String, Detail> nouveauxDetails, long quand) {
        this.indices = Map.copyOf(nouveaux);
        this.details = Map.copyOf(nouveauxDetails);
        this.maj = quand;
    }

    public void charger() {
        YamlConfiguration y = Stockage.lire(fichier, log);
        if (y == null) {
            return;
        }
        Map<String, Double> lus = new HashMap<>();
        Map<String, Detail> det = new HashMap<>();
        for (Map<?, ?> m : y.getMapList("cours")) {
            if (m.get("article") instanceof String cle && m.get("indice") instanceof Number n) {
                lus.put(cle, n.doubleValue());
                if (m.get("recents") instanceof Number r && m.get("reference") instanceof Number f && m.get("cible") instanceof Number c) {
                    det.put(cle, new Detail(r.doubleValue(), f.doubleValue(), c.doubleValue()));
                }
            }
        }
        publier(lus, det, y.getLong("maj", 0));
    }

    public synchronized boolean sauvegarder() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("maj", maj);
        List<Map<String, Object>> lignes = new ArrayList<>();
        Map<String, Detail> d = details;
        indices.forEach((cle, v) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("article", cle);
            m.put("indice", v);
            Detail x = d.get(cle);
            if (x != null) {
                m.put("recents", Math.round(x.recents() * 100.0) / 100.0);
                m.put("reference", Math.round(x.reference() * 100.0) / 100.0);
                m.put("cible", Math.round(x.cible() * 10_000.0) / 10_000.0);
            }
            lignes.add(m);
        });
        y.set("cours", lignes);
        return Stockage.ecrire(fichier, y, log);
    }
}
