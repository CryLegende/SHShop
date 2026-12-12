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
        this.modificateurs = m;
        this.venteSousAchat = venteSousAchat;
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
        Article a = e.resoudre(article);
        if (a == null || !a.vendable()) {
            return -1;
        }
        double v = a.vente * mods[1] * e.evenementVente(a) * e.marcheVente(a);
        if (venteSousAchat && a.achetable()) {
            v = Math.min(v, achat(e, a, mods));
        }
        return v;
    }

    /** Prix d'achat d'une unité, ou -1 si l'article ne s'achète pas. */
    public double achat(EtatPrix e, Article article, double[] mods) {
        Article a = e.resoudre(article);
        if (a == null || !a.achetable()) {
            return -1;
        }
        return a.achat * mods[0] * e.evenementAchat(a) * e.marcheAchat(a);
    }

    /** Prix de {@code quantite} unités, arrondi au centime. */
    public static double total(double unitaire, long quantite) {
        return arrondir(unitaire * quantite);
    }

    public static double arrondir(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
