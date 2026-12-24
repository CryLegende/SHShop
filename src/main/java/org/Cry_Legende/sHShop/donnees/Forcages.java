package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.sHShop.prix.Evenements;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.logging.Logger;

/** Évènements de prix lancés ou arrêtés à la main (donnees/evenements.yml) : ils tiennent après un redémarrage. */
public final class Forcages {

    private final File fichier;
    private final Logger log;
    private volatile Map<String, Evenements.Forcage> etat = Map.of();

    public Forcages(File dossier, Logger log) {
        this.fichier = new File(dossier, "evenements.yml");
        this.log = log;
    }

    public Map<String, Evenements.Forcage> etat() {
        return etat;
    }

    public synchronized void definir(String id, Evenements.Forcage f) {
        Map<String, Evenements.Forcage> m = new HashMap<>(etat);
        if (f == null) {
            m.remove(id);
        } else {
            m.put(id, f);
        }
        etat = Map.copyOf(m);
    }

    /**
     * Garde seulement ce que rend {@code tri} ; vrai si un lancement est parti. Fait d'un bloc : un évènement que le staff
     * lance au même instant n'est jamais effacé par le ménage.
     */
    public synchronized boolean garder(UnaryOperator<Map<String, Evenements.Forcage>> tri) {
        Map<String, Evenements.Forcage> gardes = tri.apply(etat);
        if (gardes.size() == etat.size()) {
            return false;
        }
        etat = Map.copyOf(gardes);
        return true;
    }

    public void charger() {
        YamlConfiguration y = Stockage.lire(fichier, log);
        Map<String, Evenements.Forcage> m = new HashMap<>();
        if (y != null) {
            for (Map<?, ?> l : y.getMapList("forcages")) {
                if (l.get("id") instanceof String id && l.get("marche") instanceof Boolean marche) {
                    long jusqua = l.get("jusqua") instanceof Number n ? n.longValue() : 0;
                    m.put(id, new Evenements.Forcage(marche, jusqua));
                }
            }
        }
        etat = Map.copyOf(m);
    }

    public synchronized boolean sauvegarder() {
        List<Map<String, Object>> lignes = new ArrayList<>();
        etat.forEach((id, f) -> {
            Map<String, Object> l = new LinkedHashMap<>();
            l.put("id", id);
            l.put("marche", f.marche());
            l.put("jusqua", f.jusqua());
            lignes.add(l);
        });
        YamlConfiguration y = new YamlConfiguration();
        y.set("forcages", lignes);
        return Stockage.ecrire(fichier, y, log);
    }
}
