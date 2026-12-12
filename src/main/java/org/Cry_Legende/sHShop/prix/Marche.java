package org.Cry_Legende.sHShop.prix;

import java.util.Map;

/**
 * Cours du marché d'un article : un indice borné à [1 - amplitude ; 1 + amplitude] qui suit la « largeur » des ventes, le
 * nombre de joueurs différents qui l'ont vendu chaque jour (au-dessus d'un petit seuil), et non le volume : un très gros
 * vendeur ne pèse pas plus qu'un autre joueur. Plus de vendeurs que d'habitude (moyenne récente au-dessus de la moyenne
 * de référence) : le prix baisse ; moins : il monte. L'indice ne saute pas : chaque recalcul ne fait qu'une partie du
 * chemin vers sa cible (moyenne mobile exponentielle).
 */
public final class Marche {

    /** Réglages du calcul (amplitude, sensibilite et lissage entre 0 et 1). */
    public record Reglage(double amplitude, double sensibilite, double lissage, double minimumReference, int joursRecents, int joursReference) {
    }

    private Marche() {
    }

    /**
     * Indice visé : 1 quand la référence est trop faible pour dire quelque chose, sinon 1 - amplitude × écart relatif
     * (borné à ±1 après la sensibilité).
     */
    public static double cible(double recent, double reference, Reglage r) {
        if (reference < Math.max(1e-9, r.minimumReference())) {
            return 1.0;
        }
        double ecart = (recent - reference) / reference;
        double borne = Math.clamp(ecart * r.sensibilite(), -1.0, 1.0);
        return 1.0 - r.amplitude() * borne;
    }

    /** Un pas vers la cible, puis bornage ; arrondi à 4 décimales. */
    public static double lisser(double ancien, double cible, Reglage r) {
        double a = Double.isFinite(ancien) && ancien > 0 ? ancien : 1.0;
        double v = a + Math.clamp(r.lissage(), 0.0, 1.0) * (cible - a);
        v = Math.clamp(v, 1.0 - r.amplitude(), 1.0 + r.amplitude());
        return Math.round(v * 10_000.0) / 10_000.0;
    }

    /**
     * Moyenne des vendeurs par jour sur les {@code jours} derniers jours complets ; {@code parJour} : jour (epochDay) → nombre
     * de vendeurs. Un jour sans vente compte pour zéro.
     */
    public static double moyenne(Map<Long, Integer> parJour, long aujourdhui, int jours) {
        if (jours <= 0) {
            return 0;
        }
        long total = 0;
        for (long j = aujourdhui - jours; j < aujourdhui; j++) {
            Integer n = parJour.get(j);
            if (n != null) {
                total += n;
            }
        }
        return (double) total / jours;
    }

    /** « +6 % ▲ », « -3 % ▼ » ou « 0 % » d'un indice. */
    public static int pourcent(double indice) {
        return (int) Math.round((indice - 1.0) * 100.0);
    }
}
