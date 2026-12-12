package org.Cry_Legende.sHShop.catalogue;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Lit les fichiers de categories/ (une catégorie par fichier, l'id est le nom du fichier). Une erreur de YAML est une
 * erreur du fichier (il n'est pas chargé) ; un article ou un décor mal écrit est seulement ignoré avec un avertissement.
 */
public final class ChargeurCatalogue {

    /** Le catalogue lu, les fichiers illisibles (« fichier : erreur ») et les avertissements. */
    public record Resultat(Catalogue catalogue, List<String> erreurs, List<String> avertissements) {
    }

    private ChargeurCatalogue() {
    }

    /** Toutes les catégories du dossier, par nom de fichier. */
    public static Resultat charger(File dossier, Article.Comparaison defaut, Predicate<Material> valide) {
        Map<String, String> textes = new LinkedHashMap<>();
        List<String> erreurs = new ArrayList<>();
        File[] fichiers = dossier.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (fichiers != null) {
            Arrays.sort(fichiers, Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT)));
            for (File f : fichiers) {
                try {
                    textes.put(f.getName(), Files.readString(f.toPath(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    erreurs.add("categories/" + f.getName() + " : " + e.getMessage());
                }
            }
        }
        Resultat r = depuisTextes(textes, defaut, valide);
        erreurs.addAll(r.erreurs());
        return new Resultat(r.catalogue(), erreurs, r.avertissements());
    }

    /** Catégories écrites en YAML, par nom de fichier (« blocs.yml »). */
    public static Resultat depuisTextes(Map<String, String> fichiers, Article.Comparaison defaut, Predicate<Material> valide) {
        List<String> erreurs = new ArrayList<>();
        List<String> avertissements = new ArrayList<>();
        List<Categorie> categories = new ArrayList<>();
        int[] index = {0};
        for (Map.Entry<String, String> f : fichiers.entrySet()) {
            String nomFichier = f.getKey();
            String id = nomFichier.toLowerCase(Locale.ROOT).replaceFirst("\\.yml$", "");
            YamlConfiguration y = new YamlConfiguration();
            try {
                String t = f.getValue();
                y.loadFromString(!t.isEmpty() && t.charAt(0) == '﻿' ? t.substring(1) : t);
            } catch (InvalidConfigurationException e) {
                String m = String.valueOf(e.getMessage());
                int ligne = m.indexOf('\n');
                erreurs.add("categories/" + nomFichier + " : " + (ligne < 0 ? m : m.substring(0, ligne)));
                continue;
            }
            categories.add(categorie(id, y, defaut, valide, index, avertissements));
        }
        Catalogue c = new Catalogue(categories);
        masques(c, avertissements);
        return new Resultat(c, erreurs, avertissements);
    }

    private static Categorie categorie(String id, ConfigurationSection y, Article.Comparaison defaut, Predicate<Material> valide,
                                       int[] index, List<String> avert) {
        String fichier = "categories/" + id + ".yml";
        int lignes = Math.clamp(y.getInt("lignes", 6), 1, 6);
        int taille = lignes * 9;
        String permission = y.getString("permission", "");
        DescriptionObjet remplissage = DescriptionObjet.lire(y, "remplissage", fichier + " (remplissage)", valide, false, avert::add);
        int precedent = caseBouton(y, "boutons.precedent", taille, fichier, avert);
        int retour = caseBouton(y, "boutons.retour", taille, fichier, avert);
        int suivant = caseBouton(y, "boutons.suivant", taille, fichier, avert);

        List<Categorie.Decor> decors = new ArrayList<>();
        ConfigurationSection d = y.getConfigurationSection("decors");
        if (d != null) {
            for (String nom : d.getKeys(false)) {
                ConfigurationSection s = d.getConfigurationSection(nom);
                String ou = fichier + " (decors." + nom + ")";
                if (s == null) {
                    avert.add(ou + " : section attendue");
                    continue;
                }
                int c = s.getInt("case", -1);
                if (c < 0 || c >= taille) {
                    avert.add(ou + " : case " + c + " hors du menu (0 à " + (taille - 1) + ")");
                    continue;
                }
                DescriptionObjet objet = DescriptionObjet.lire(s, "objet", ou, valide, false, avert::add);
                if (objet == null) {
                    continue;
                }
                Set<Integer> pages = new HashSet<>(s.getIntegerList("pages"));
                decors.add(new Categorie.Decor(nom, c, objet, Set.copyOf(pages)));
            }
        }

        List<Article> articles = new ArrayList<>();
        Set<String> occupees = new HashSet<>();
        ConfigurationSection a = y.getConfigurationSection("articles");
        if (a != null) {
            for (String brut : a.getKeys(false)) {
                String artId = brut.toLowerCase(Locale.ROOT);
                String ou = fichier + " (articles." + brut + ")";
                ConfigurationSection s = a.getConfigurationSection(brut);
                if (s == null) {
                    avert.add(ou + " : section attendue");
                    continue;
                }
                DescriptionObjet objet = DescriptionObjet.lire(s, "objet", ou, valide, false, avert::add);
                if (objet == null) {
                    if (!s.contains("objet")) {
                        avert.add(ou + " : objet absent");
                    }
                    continue;
                }
                int page = Math.max(1, s.getInt("page", 1));
                int c = s.getInt("case", -1);
                if (c < 0 || c >= taille) {
                    avert.add(ou + " : case " + c + " hors du menu (0 à " + (taille - 1) + ")");
                    continue;
                }
                if (!occupees.add(page + ":" + c)) {
                    avert.add(ou + " : la case " + c + " de la page " + page + " est déjà prise, article ignoré");
                    continue;
                }
                double achat = prix(s, "achat", ou, avert);
                double vente = prix(s, "vente", ou, avert);
                if (achat <= 0 && vente <= 0) {
                    avert.add(ou + " : ni achat ni vente, l'article est seulement affiché");
                }
                articles.add(new Article(id, artId, index[0]++, objet, page, c, achat, vente,
                        Article.Comparaison.lire(s.getString("comparer"), defaut), s.getString("permission", ""),
                        s.getBoolean("marche", true), permission));
            }
        }
        // un décor posé sur la case d'un article le cache (et le laisse cliquable)
        for (Categorie.Decor dec : decors) {
            for (Article art : articles) {
                if (art.caseMenu == dec.caseMenu() && dec.surPage(art.page)) {
                    avert.add(fichier + " (decors." + dec.id() + ") : couvre l'article " + art.id + " (case " + art.caseMenu + ", page " + art.page + ")");
                }
            }
        }
        String titre = y.getString("titre", "&8&lShop &8| " + id);
        return new Categorie(id, titre, lignes, permission, remplissage, precedent, retour, suivant, decors, articles);
    }

    /** Prix d'un article : nombre, ou texte lisible (« 1,5 ») avec un avertissement ; absent ou illisible : -1. */
    private static double prix(ConfigurationSection s, String cle, String ou, List<String> avert) {
        if (!s.contains(cle)) {
            return -1;
        }
        Object v = s.get(cle);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        String t = String.valueOf(v).strip().replace(" ", "").replace(',', '.');
        try {
            double d = Double.parseDouble(t);
            avert.add(ou + " : " + cle + " écrit en texte (« " + v + " »), lu " + d + " ; l'écrire sans guillemets");
            return d;
        } catch (NumberFormatException e) {
            avert.add(ou + " : " + cle + " illisible (« " + v + " »), ignoré");
            return -1;
        }
    }

    /** Un même objet vendu par deux articles de même comparaison : le second ne se vendrait jamais. */
    private static void masques(Catalogue c, List<String> avert) {
        Map<String, Article> vus = new HashMap<>();
        for (Article a : c.articles()) {
            if (!a.vendable() || (a.comparer == Article.Comparaison.COMPLET && !a.prototypeNu())) {
                continue;
            }
            String cle = a.materiau.name() + "|" + a.comparer;
            Article premier = vus.get(cle);
            if (premier == null) {
                vus.put(cle, a);
            } else if (premier.permission.isEmpty() && premier.permissionCategorie.isEmpty()) {
                avert.add("categories/" + a.categorie + ".yml (articles." + a.id + ") : " + a.materiau.name() + " est déjà vendu par "
                        + premier.cle + ", cet article ne se vendra jamais");
            }
        }
    }

    private static int caseBouton(ConfigurationSection y, String chemin, int taille, String fichier, List<String> avert) {
        if (!y.contains(chemin)) {
            return -1;
        }
        int c = y.getInt(chemin, -1);
        if (c < 0 || c >= taille) {
            avert.add(fichier + " (" + chemin + ") : case " + c + " hors du menu, celle de menu.yml est gardée");
            return -1;
        }
        return c;
    }
}
