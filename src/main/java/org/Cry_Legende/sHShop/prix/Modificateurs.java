package org.Cry_Legende.sHShop.prix;

import org.Cry_Legende.sHShop.Cles;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.permissions.Permissible;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Modificateurs de prix donnés par permission (section « modificateurs » de config.yml) : chaque nœud change le prix
 * d'achat et de vente d'un pourcentage. Pour un joueur qui en a plusieurs, le meilleur s'applique à chaque sens : le prix
 * d'achat le plus bas, le prix de vente le plus haut.
 */
public final class Modificateurs {

    public record Noeud(String permission, double achat, double vente) {
    }

    public static final Modificateurs AUCUN = new Modificateurs(List.of());
    private static final double[] NEUTRE = {1.0, 1.0};

    private final List<Noeud> noeuds;

    public Modificateurs(List<Noeud> noeuds) {
        this.noeuds = List.copyOf(noeuds);
    }

    /** Liste de {permission, achat, vente} (pourcentages : -10 = 10 % de moins, 5 = 5 % de plus). */
    public static Modificateurs lire(ConfigurationSection config, Consumer<String> avertir) {
        List<Noeud> out = new ArrayList<>();
        for (Map<?, ?> m : config.getMapList("modificateurs")) {
            Object p = m.get("permission");
            if (!(p instanceof String perm) || perm.isBlank()) {
                avertir.accept("config.yml (modificateurs) : entrée sans permission ignorée " + m);
                continue;
            }
            String ou = "config.yml (modificateurs, " + perm.strip() + ")";
            Cles.verifier(m.keySet(), List.of("permission", "achat", "vente"), ou, avertir);
            out.add(new Noeud(perm.strip(), multiplicateur(m.get("achat"), ou + " achat", avertir),
                    multiplicateur(m.get("vente"), ou + " vente", avertir)));
        }
        return new Modificateurs(out);
    }

    private static double multiplicateur(Object pourcent, String ou, Consumer<String> avertir) {
        if (pourcent != null && !(pourcent instanceof Number)) {
            avertir.accept(ou + " : nombre attendu, « " + pourcent + " » ignoré (5 = 5 % de plus, -5 = 5 % de moins)");
        }
        double p = pourcent instanceof Number n ? n.doubleValue() : 0;
        return Math.max(0, 1 + p / 100.0);
    }

    public boolean vide() {
        return noeuds.isEmpty();
    }

    public List<Noeud> noeuds() {
        return noeuds;
    }

    /** {multiplicateur d'achat, multiplicateur de vente} pour ce joueur ; null ou aucun nœud : {1, 1}. */
    public double[] pour(Permissible p) {
        if (p == null || noeuds.isEmpty()) {
            return NEUTRE;
        }
        double achat = Double.NaN;
        double vente = Double.NaN;
        for (Noeud n : noeuds) {
            if (p.hasPermission(n.permission())) {
                achat = Double.isNaN(achat) ? n.achat() : Math.min(achat, n.achat());
                vente = Double.isNaN(vente) ? n.vente() : Math.max(vente, n.vente());
            }
        }
        if (Double.isNaN(achat)) {
            return NEUTRE;
        }
        return new double[]{achat, vente};
    }
}
