package org.Cry_Legende.sHShop.batons;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Section affichage-3d de batons.yml : comment SH3DItems montre les bâtons.
 *
 * @param modele   le modèle, vide : aucun bâton en 3D
 * @param aspects  à partir de quel multiplicateur, quel aspect du modèle
 * @param parBaton l'aspect d'un bâton à part, par id
 * @param ruban    utilisations à partir desquelles un bâton porte un ruban d'or, 0 : jamais
 */
record Affichage3D(String modele, TreeMap<Double, String> aspects, Map<String, String> parBaton, int ruban) {

    static Affichage3D lire(ConfigurationSection c) {
        TreeMap<Double, String> aspects = new TreeMap<>();
        ConfigurationSection s = c.getConfigurationSection("affichage-3d.aspects");
        if (s != null) {
            for (String nom : s.getKeys(false)) {
                aspects.put(s.getDouble(nom), nom);
            }
        }
        Map<String, String> parBaton = new HashMap<>();
        ConfigurationSection b = c.getConfigurationSection("affichage-3d.par-baton");
        if (b != null) {
            for (String id : b.getKeys(false)) {
                parBaton.put(id.strip().toLowerCase(Locale.ROOT), b.getString(id, ""));
            }
        }
        return new Affichage3D(c.getString("affichage-3d.modele", "").strip(), aspects, parBaton, c.getInt("affichage-3d.ruban", 0));
    }

    /** L'aspect de ce bâton ; null : le premier du modèle. */
    String aspect(String id, double multiplicateur) {
        String aPart = parBaton.get(id.toLowerCase(Locale.ROOT));
        if (aPart != null && !aPart.isEmpty()) {
            return aPart;
        }
        Map.Entry<Double, String> e = aspects.floorEntry(multiplicateur + 1e-9);
        return e == null ? null : e.getValue();
    }

    /** « 1 », « 1,3 », « 1,25 ». */
    static String court(double m) {
        long centiemes = Math.round(m * 100);
        long reste = centiemes % 100;
        return centiemes / 100 + (reste == 0 ? "" : reste % 10 == 0 ? "," + reste / 10 : "," + (reste < 10 ? "0" : "") + reste);
    }
}
