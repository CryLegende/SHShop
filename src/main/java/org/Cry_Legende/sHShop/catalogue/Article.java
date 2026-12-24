package org.Cry_Legende.sHShop.catalogue;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.Permissible;

import java.util.List;
import java.util.function.Consumer;

/**
 * Un article d'une catégorie : l'objet, sa place dans le menu et ses prix de base (à l'unité). Clé unique
 * {@code <categorie>:<id>}. {@link #index} numérote les articles d'un même catalogue (tableaux de prix).
 */
public final class Article {

    /** Comment un objet de l'inventaire est reconnu comme cet article. */
    public enum Comparaison {
        /** Même matériau et aucune donnée en plus (nom, description, enchantements, usure, données de plugin...). */
        COMPLET,
        /** Même matériau, quoi qu'il porte. */
        MATERIAU;

        /** La comparaison écrite, ou {@code defaut} sans texte ; un mot inconnu prend aussi le défaut, avec un avertissement. */
        public static Comparaison lire(String texte, Comparaison defaut, String ou, Consumer<String> avertir) {
            if (texte == null || texte.isBlank()) {
                return defaut;
            }
            return switch (texte.strip().toLowerCase(java.util.Locale.ROOT)) {
                case "materiau", "matériau", "material" -> MATERIAU;
                case "complet", "full" -> COMPLET;
                default -> {
                    avertir.accept(ou + " : comparaison inconnue « " + texte + " » (complet ou materiau), « "
                            + defaut.name().toLowerCase(java.util.Locale.ROOT) + " » gardé");
                    yield defaut;
                }
            };
        }
    }

    public final String categorie;
    public final String id;
    public final String cle;
    public final int index;
    public final DescriptionObjet objet;
    public final Material materiau;
    public final int page;
    public final int caseMenu;
    /** Prix d'achat d'une unité, ou -1 : ne s'achète pas. */
    public final double achat;
    /** Prix de vente d'une unité, ou -1 : ne se vend pas. */
    public final double vente;
    public final Comparaison comparer;
    public final String permission;
    /** Faux : l'article ne suit pas le cours du marché. */
    public final boolean marche;
    /** Permission de sa catégorie (vide = tout le monde). */
    public final String permissionCategorie;
    private volatile ItemStack prototype;

    public Article(String categorie, String id, int index, DescriptionObjet objet, int page, int caseMenu, double achat, double vente,
                   Comparaison comparer, String permission, boolean marche, String permissionCategorie) {
        this.categorie = categorie;
        this.id = id;
        this.cle = categorie + ":" + id;
        this.index = index;
        this.objet = objet;
        this.materiau = objet.materiau;
        this.page = page;
        this.caseMenu = caseMenu;
        this.achat = achat > 0 ? achat : -1;
        this.vente = vente > 0 ? vente : -1;
        this.comparer = comparer;
        this.permission = permission == null ? "" : permission.strip();
        this.marche = marche;
        this.permissionCategorie = permissionCategorie == null ? "" : permissionCategorie.strip();
    }

    public boolean achetable() {
        return achat > 0;
    }

    public boolean vendable() {
        return vente > 0;
    }

    /** Le joueur a le droit de cet article et de sa catégorie (null : aucun contrôle). */
    public boolean autorise(Permissible p) {
        return p == null || ((permissionCategorie.isEmpty() || p.hasPermission(permissionCategorie))
                && (permission.isEmpty() || p.hasPermission(permission)));
    }

    /** L'objet donné à l'achat et comparé à la vente (quantité 1), construit une fois. */
    public ItemStack prototype() {
        ItemStack p = prototype;
        if (p == null) {
            p = objet.construire(t -> t, materiau, List.of(), 1, null);
            prototype = p;
        }
        return p;
    }

    /** L'objet de l'article est un objet nu : la comparaison complète se limite à « aucune donnée ». */
    public boolean prototypeNu() {
        return objet.sansDonnees();
    }

    @Override
    public String toString() {
        return cle;
    }
}
