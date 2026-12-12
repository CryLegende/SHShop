package org.Cry_Legende.sHShop.catalogue;

import org.bukkit.permissions.Permissible;

import java.util.List;
import java.util.Set;

/**
 * Une catégorie (un fichier de categories/) : titre, taille, permission, remplissage, décors et articles rangés par page.
 * Les cases des boutons valent -1 quand la catégorie garde celles de menu.yml.
 */
public final class Categorie {

    /** Case sans prix montrée sur chaque page, ou sur les pages données. */
    public record Decor(String id, int caseMenu, DescriptionObjet objet, Set<Integer> pages) {
        public boolean surPage(int page) {
            return pages.isEmpty() || pages.contains(page);
        }
    }

    public final String id;
    public final String titre;
    public final int lignes;
    public final String permission;
    public final DescriptionObjet remplissage;
    public final int casePrecedent;
    public final int caseRetour;
    public final int caseSuivant;
    public final List<Decor> decors;
    public final List<Article> articles;
    public final int pages;
    /** [page - 1][case] : l'article posé là, ou null. */
    private final Article[][] grille;

    public Categorie(String id, String titre, int lignes, String permission, DescriptionObjet remplissage, int casePrecedent,
                     int caseRetour, int caseSuivant, List<Decor> decors, List<Article> articles) {
        this.id = id;
        this.titre = titre;
        this.lignes = lignes;
        this.permission = permission == null ? "" : permission.strip();
        this.remplissage = remplissage;
        this.casePrecedent = casePrecedent;
        this.caseRetour = caseRetour;
        this.caseSuivant = caseSuivant;
        this.decors = List.copyOf(decors);
        this.articles = List.copyOf(articles);
        int max = 1;
        for (Article a : articles) {
            max = Math.max(max, a.page);
        }
        this.pages = max;
        this.grille = new Article[max][lignes * 9];
        for (Article a : articles) {
            if (grille[a.page - 1][a.caseMenu] == null) {
                grille[a.page - 1][a.caseMenu] = a;
            }
        }
    }

    public Article article(int page, int caseMenu) {
        if (page < 1 || page > pages || caseMenu < 0 || caseMenu >= lignes * 9) {
            return null;
        }
        return grille[page - 1][caseMenu];
    }

    public boolean autorise(Permissible p) {
        return permission.isEmpty() || p.hasPermission(permission);
    }
}
