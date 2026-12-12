package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Les objets d'une vente, regroupés par article. Chaque groupe garde ses lots d'objets identiques (pour le rachat) ; une
 * vente lue dans l'inventaire garde aussi les cases touchées, pour les vider puis, si le paiement échoue, les remettre.
 */
public final class Panier {

    /** Des objets identiques : un modèle et leur nombre. */
    public static final class Lot {
        public final ItemStack modele;
        public int quantite;
        public double net;

        Lot(ItemStack modele) {
            this.modele = modele;
        }
    }

    /** Les objets d'un même article, puis leurs prix une fois calculés. */
    public static final class Groupe {
        public final Article article;
        public long quantite;
        public double unite;
        public double brut;
        public double net;
        public final List<Lot> lots = new ArrayList<>(1);

        Groupe(Article article) {
            this.article = article;
        }
    }

    final List<Groupe> groupes = new ArrayList<>(8);
    private final Map<Article, Groupe> parArticle = new HashMap<>(16);
    // cases de l'inventaire touchées : case, objet de la case (vue directe sur la case), quantité d'origine, quantité
    // prise, modèle de son lot (pour la remettre telle quelle si le paiement échoue)
    int nbCases;
    int[] cases = new int[8];
    ItemStack[] originaux = new ItemStack[8];
    int[] quantites = new int[8];
    int[] pris = new int[8];
    ItemStack[] modeles = new ItemStack[8];

    /** Ajoute des objets ; rend le modèle de leur lot (objet identique, quantité 1). */
    public ItemStack ajouter(Article a, ItemStack objet, int quantite) {
        Groupe g = parArticle.get(a);
        if (g == null) {
            g = new Groupe(a);
            parArticle.put(a, g);
            groupes.add(g);
        }
        g.quantite += quantite;
        Lot lot = null;
        if (a.comparer == Article.Comparaison.COMPLET) {
            // comparaison complète : tous les objets de l'article sont identiques à son prototype
            if (g.lots.isEmpty()) {
                g.lots.add(new Lot(a.prototype()));
            }
            lot = g.lots.getFirst();
        } else {
            for (Lot l : g.lots) {
                if (l.modele.isSimilar(objet)) {
                    lot = l;
                    break;
                }
            }
            if (lot == null) {
                lot = new Lot(objet.asOne());
                g.lots.add(lot);
            }
        }
        lot.quantite += quantite;
        return lot.modele;
    }

    void noterCase(int c, ItemStack original, int n, ItemStack modele) {
        if (nbCases == cases.length) {
            int t = nbCases * 2;
            cases = java.util.Arrays.copyOf(cases, t);
            originaux = java.util.Arrays.copyOf(originaux, t);
            quantites = java.util.Arrays.copyOf(quantites, t);
            pris = java.util.Arrays.copyOf(pris, t);
            modeles = java.util.Arrays.copyOf(modeles, t);
        }
        cases[nbCases] = c;
        originaux[nbCases] = original;
        quantites[nbCases] = original.getAmount();
        pris[nbCases] = n;
        modeles[nbCases] = modele;
        nbCases++;
    }

    public boolean vide() {
        return groupes.isEmpty();
    }

    public List<Groupe> groupes() {
        return groupes;
    }

    public long quantite() {
        long n = 0;
        for (Groupe g : groupes) {
            n += g.quantite;
        }
        return n;
    }
}
