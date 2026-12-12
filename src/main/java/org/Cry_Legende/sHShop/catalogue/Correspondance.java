package org.Cry_Legende.sHShop.catalogue;

import org.bukkit.permissions.Permissible;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * La règle qui reconnaît un objet de l'inventaire parmi les articles candidats de son matériau (rangés du plus précis au
 * moins précis). « complet » : l'objet ne porte rien de plus que celui de l'article (un objet renommé, décrit, enchanté,
 * usé ou marqué par un plugin ne se vend pas comme l'objet nu) ; « materiau » : le matériau suffit.
 */
public final class Correspondance {

    private Correspondance() {
    }

    /**
     * @param aDesDonnees vrai si l'objet porte des données (lu au plus une fois, seulement si besoin)
     * @param semblable   l'objet est identique au prototype de l'article (pour un article décrit avec des données)
     * @param joueur      droits contrôlés, ou null
     */
    public static Article choisir(Article[] candidats, BooleanSupplier aDesDonnees, Predicate<Article> semblable, Permissible joueur) {
        int donnees = -1;
        for (Article a : candidats) {
            if (!a.autorise(joueur)) {
                continue;
            }
            if (a.comparer == Article.Comparaison.MATERIAU) {
                return a;
            }
            if (a.prototypeNu()) {
                if (donnees < 0) {
                    donnees = aDesDonnees.getAsBoolean() ? 1 : 0;
                }
                if (donnees == 0) {
                    return a;
                }
            } else if (semblable.test(a)) {
                return a;
            }
        }
        return null;
    }
}
