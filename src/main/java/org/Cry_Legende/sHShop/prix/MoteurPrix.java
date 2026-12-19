package org.Cry_Legende.sHShop.prix;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.bukkit.permissions.Permissible;

/**
 * Le seul calcul des prix, pour les menus, /vendre et l'API : prix unitaire = base × modificateur de permission ×
 * évènements actifs × cours du marché. À la vente, le barème du joueur s'applique ensuite sur le total (voir
 * {@link Bareme}). Avec {@code venteSousAchat}, un article ne se vend jamais plus cher qu'il ne s'achète au même joueur.
 */
public final class MoteurPrix {

    private volatile EtatPrix etat;
    private volatile Modificateurs modificateurs = Modificateurs.AUCUN;
    private volatile boolean venteSousAchat = true;
    private volatile boolean achatGratuit;

    public MoteurPrix(EtatPrix etat) {
        this.etat = etat;
    }

    public EtatPrix etat() {
        return etat;
    }

    public void publier(EtatPrix nouveau) {
        this.etat = nouveau;
    }

    public void regler(Modificateurs m, boolean venteSousAchat) {
        regler(m, venteSousAchat, false);
    }

    /** {@code achatGratuit} : un prix d'achat ramené à 0 (évènement, modificateur) donne l'objet ; sinon il ne s'achète plus. */
    public void regler(Modificateurs m, boolean venteSousAchat, boolean achatGratuit) {
        this.modificateurs = m;
        this.venteSousAchat = venteSousAchat;
        this.achatGratuit = achatGratuit;
    }

    public Modificateurs modificateurs() {
        return modificateurs;
    }

    /** {achat, vente} du joueur (null : sans modificateur). Une fois par opération, pas par objet. */
    public double[] modificateurs(Permissible joueur) {
        return modificateurs.pour(joueur);
    }

    /** Prix de vente d'une unité, ou -1 si l'article ne se vend pas. */
    public double vente(EtatPrix e, Article article, double[] mods) {
        return vente(e, article, mods, true);
    }

    /**
     * Prix de vente d'une unité, avec ou sans les évènements de prix (sans : le prix normal, pour le bonus d'un
     * évènement et le prix barré), ou -1 si l'article ne se vend pas. La vente ne dépasse jamais l'achat calculé de la
     * même façon ({@code venteSousAchat}).
     */
    public double vente(EtatPrix e, Article article, double[] mods, boolean evenements) {
        Article a = e.resoudre(article);
        if (a == null || !a.vendable()) {
            return -1;
        }
        double v = a.vente * mods[1] * (evenements ? e.evenementVente(a) : 1.0) * e.marcheVente(a);
        if (venteSousAchat && a.achetable()) {
            double achat = achat(e, a, mods, evenements);
            if (achat >= 0) {
                v = Math.min(v, achat);
            }
        }
        // un prix ramené à 0 (évènement, modificateur) : l'article ne se vend plus, rien n'est retiré pour rien
        return v > 0 ? v : -1;
    }

    /** Prix d'achat d'une unité, ou -1 si l'article ne s'achète pas. */
    public double achat(EtatPrix e, Article article, double[] mods) {
        return achat(e, article, mods, true);
    }

    /** Prix d'achat d'une unité, avec ou sans les évènements de prix, ou -1 si l'article ne s'achète pas. */
    public double achat(EtatPrix e, Article article, double[] mods, boolean evenements) {
        Article a = e.resoudre(article);
        if (a == null || !a.achetable()) {
            return -1;
        }
        double v = a.achat * mods[0] * (evenements ? e.evenementAchat(a) : 1.0) * e.marcheAchat(a);
        return v > 0 ? v : achatGratuit ? 0 : -1;
    }

    /** Prix de {@code quantite} unités, arrondi au centime. */
    public static double total(double unitaire, long quantite) {
        return arrondir(unitaire * quantite);
    }

    public static double arrondir(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
