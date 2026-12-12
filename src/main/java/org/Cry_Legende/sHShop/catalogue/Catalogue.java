package org.Cry_Legende.sHShop.catalogue;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.Permissible;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Toutes les catégories et leurs articles, figés : un rechargement en construit un nouveau et le remplace d'un bloc.
 * Deux index par matériau (vente, achat) donnent en temps constant les articles candidats d'un objet ; pour un même
 * matériau, les articles à comparaison complète avec données passent d'abord, puis les objets nus, puis « materiau ».
 */
public final class Catalogue {

    public static final Catalogue VIDE = new Catalogue(List.of());

    private final Map<String, Categorie> categories;
    private final Map<String, Article> parCle;
    private final List<Article> articles;
    private final Article[][] vente;
    private final Article[][] achat;

    public Catalogue(List<Categorie> liste) {
        Map<String, Categorie> c = new LinkedHashMap<>();
        Map<String, Article> cles = new LinkedHashMap<>();
        List<Article> tous = new ArrayList<>();
        for (Categorie cat : liste) {
            c.put(cat.id, cat);
            for (Article a : cat.articles) {
                cles.put(a.cle, a);
                tous.add(a);
            }
        }
        tous.sort(Comparator.comparingInt(a -> a.index));
        this.categories = Collections.unmodifiableMap(c);
        this.parCle = Collections.unmodifiableMap(cles);
        this.articles = List.copyOf(tous);
        int n = Material.values().length;
        this.vente = index(tous, n, Article::vendable);
        this.achat = index(tous, n, Article::achetable);
    }

    private static Article[][] index(List<Article> tous, int n, Predicate<Article> garde) {
        List<List<Article>> parMat = new ArrayList<>(Collections.nCopies(n, null));
        for (Article a : tous) {
            if (!garde.test(a)) {
                continue;
            }
            int o = a.materiau.ordinal();
            if (parMat.get(o) == null) {
                parMat.set(o, new ArrayList<>(1));
            }
            parMat.get(o).add(a);
        }
        Article[][] out = new Article[n][];
        for (int i = 0; i < n; i++) {
            List<Article> l = parMat.get(i);
            if (l != null) {
                l.sort(Comparator.comparingInt(Catalogue::rang));
                out[i] = l.toArray(Article[]::new);
            }
        }
        return out;
    }

    /** Ordre des candidats d'un matériau : le plus précis d'abord. */
    static int rang(Article a) {
        if (a.comparer == Article.Comparaison.MATERIAU) {
            return 2;
        }
        return a.prototypeNu() ? 1 : 0;
    }

    public Map<String, Categorie> categories() {
        return categories;
    }

    public Categorie categorie(String id) {
        return id == null ? null : categories.get(id.toLowerCase(Locale.ROOT));
    }

    public Article article(String cle) {
        return cle == null ? null : parCle.get(cle.toLowerCase(Locale.ROOT));
    }

    /** Tous les articles, par index. */
    public List<Article> articles() {
        return articles;
    }

    /** Article vendable de ce matériau pour un objet nu (sans contrôle de permission), ou null. */
    public Article premierVendable(Material m) {
        return objetNu(m == null ? null : vente[m.ordinal()]);
    }

    /** Article achetable de ce matériau pour un objet nu, ou null. */
    public Article premierAchetable(Material m) {
        return objetNu(m == null ? null : achat[m.ordinal()]);
    }

    private static Article objetNu(Article[] c) {
        if (c == null) {
            return null;
        }
        for (Article a : c) {
            if (rang(a) > 0) {
                return a;
            }
        }
        return c[0];
    }

    /** Article vendable qui reconnaît cet objet pour ce joueur (null : sans contrôle de permission), ou null. */
    public Article pourVente(ItemStack objet, Permissible joueur) {
        if (objet == null) {
            return null;
        }
        Material m = objet.getType();
        return choisir(vente[m.ordinal()], objet, joueur);
    }

    /** Article achetable qui correspond à cet objet, ou null. */
    public Article pourAchat(ItemStack objet, Permissible joueur) {
        if (objet == null) {
            return null;
        }
        return choisir(achat[objet.getType().ordinal()], objet, joueur);
    }

    private static Article choisir(Article[] candidats, ItemStack objet, Permissible joueur) {
        if (candidats == null) {
            return null;
        }
        return Correspondance.choisir(candidats, objet::hasItemMeta, a -> a.prototype().isSimilar(objet), joueur);
    }
}
