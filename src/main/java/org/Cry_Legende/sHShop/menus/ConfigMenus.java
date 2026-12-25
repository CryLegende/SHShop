package org.Cry_Legende.sHShop.menus;

import org.Cry_Legende.sHShop.Cles;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Le contenu de menu.yml, lu d'un bloc et figé. */
public final class ConfigMenus {

    /** Un bouton : ses cases, son objet et ce qu'il fait (une seule action renseignée). */
    public record Bouton(String id, int[] cases, DescriptionObjet objet, String categorie, List<String> commandes, String action,
                         boolean siEvenement, String commande, boolean siAucunEvenement) {
        public int premiere() {
            return cases.length == 0 ? -1 : cases[0];
        }
    }

    public record Principal(String titre, int lignes, DescriptionObjet remplissage, List<Bouton> boutons) {
    }

    public record Quantite(String titreAchat, String titreVente, int lignes, DescriptionObjet remplissage, int caseObjet,
                           List<String> loreAchat, List<String> loreVente, Map<String, Bouton> boutons) {
        public Bouton bouton(String id) {
            return boutons.get(id);
        }
    }

    public record Piles(String titre, int lignes, DescriptionObjet remplissage, int de, int a, int[] cases, DescriptionObjet bouton,
                        String nomUnePile, DescriptionObjet impossible, Bouton retour) {
    }

    /** @param voilerInvendable dans l'inventaire du joueur, ce qui ne se vend pas se voile tant que le menu est ouvert */
    public record Depot(String titre, int lignes, DescriptionObjet remplissage, boolean voilerInvendable, List<String> lorePile,
                        List<String> loreInvendable, int colonneValider, DescriptionObjet valider, DescriptionObjet validerVide, int colonneAnnuler,
                        DescriptionObjet annuler) {
    }

    public record Rachat(String titre, String titreAutre, Bouton precedent, Bouton suivant, Bouton info, DescriptionObjet infoAutre,
                         Bouton retour, List<String> loreEntree, List<String> loreEntreeAutre) {
    }

    public record Recherche(String titre, int lignes, DescriptionObjet remplissage, int[] cases) {
    }

    private static final List<String> CLES_BOUTON = List.of("case", "cases", "objet", "categorie", "commandes", "action", "si-evenement",
            "commande");
    /** Sections de menu.yml aux clés libres : les boutons du menu principal et chaque objet décrit. */
    public static final String[] CONTENUS = {"principal.boutons", "*.remplissage", "*.*.objet", "quantite.boutons.*.objet", "piles.bouton",
            "piles.bouton-impossible"};
    public static final List<String> BOUTONS_QUANTITE = List.of("definir-1", "retirer-10", "retirer-1", "ajouter-1", "ajouter-10",
            "definir-16", "definir-64", "acheter", "vendre", "tout-vendre", "acheter-plus", "precise", "remplir", "retour");

    public final Principal principal;
    public final Bouton precedent;
    public final Bouton retour;
    public final Bouton suivant;
    public final List<String> loreArticle;
    public final Quantite quantite;
    public final Piles piles;
    public final Depot depot;
    public final Rachat rachat;
    public final Recherche recherche;

    private ConfigMenus(ConfigurationSection y, Predicate<Material> valide, Consumer<String> avertir) {
        ConfigurationSection p = section(y, "principal");
        int lignesP = lignes(p, 5);
        List<Bouton> boutons = new ArrayList<>();
        ConfigurationSection b = p.getConfigurationSection("boutons");
        if (b != null) {
            for (String id : b.getKeys(false)) {
                Bouton bt = bouton(b, id, "menu.yml (principal.boutons." + id + ")", lignesP * 9, valide, avertir);
                if (bt != null) {
                    boutons.add(bt);
                }
            }
        }
        this.principal = new Principal(p.getString("titre", "&8&lShop"), lignesP,
                DescriptionObjet.lire(p, "remplissage", "menu.yml (principal.remplissage)", valide, false, avertir), List.copyOf(boutons));

        ConfigurationSection c = section(y, "boutons-communs");
        this.precedent = bouton(c, "precedent", "menu.yml (boutons-communs.precedent)", 54, valide, avertir);
        this.retour = bouton(c, "retour", "menu.yml (boutons-communs.retour)", 54, valide, avertir);
        this.suivant = bouton(c, "suivant", "menu.yml (boutons-communs.suivant)", 54, valide, avertir);
        this.loreArticle = List.copyOf(y.getStringList("lore-article"));

        ConfigurationSection q = section(y, "quantite");
        int lignesQ = lignes(q, 4);
        Map<String, Bouton> bq = new LinkedHashMap<>();
        ConfigurationSection qb = q.getConfigurationSection("boutons");
        for (String id : BOUTONS_QUANTITE) {
            Bouton bt = qb == null ? null : bouton(qb, id, "menu.yml (quantite.boutons." + id + ")", lignesQ * 9, valide, avertir);
            if (bt != null) {
                bq.put(id, bt);
            }
        }
        this.quantite = new Quantite(q.getString("titre-achat", "&8&lAchat &8| {objet}"), q.getString("titre-vente", "&8&lVente &8| {objet}"),
                lignesQ, DescriptionObjet.lire(q, "remplissage", "menu.yml (quantite.remplissage)", valide, false, avertir),
                Math.clamp(q.getInt("case-objet", 13), 0, lignesQ * 9 - 1), q.getStringList("lore-achat"), q.getStringList("lore-vente"),
                Map.copyOf(bq));

        ConfigurationSection pi = section(y, "piles");
        int lignesPi = lignes(pi, 5);
        int de = Math.max(1, pi.getInt("de", 1));
        int a = Math.max(de, pi.getInt("a", 34));
        this.piles = new Piles(pi.getString("titre", "&8&lAchat &8| {objet} (Stack)"), lignesPi,
                DescriptionObjet.lire(pi, "remplissage", "menu.yml (piles.remplissage)", valide, false, avertir), de, a,
                cases(pi.getStringList("cases"), lignesPi * 9, "menu.yml (piles.cases)", avertir),
                DescriptionObjet.lire(pi, "bouton", "menu.yml (piles.bouton)", valide, true, avertir),
                pi.getString("nom-une-pile", ""),
                DescriptionObjet.lire(pi, "bouton-impossible", "menu.yml (piles.bouton-impossible)", valide, true, avertir),
                bouton(pi, "retour", "menu.yml (piles.retour)", lignesPi * 9, valide, avertir));

        ConfigurationSection d = section(y, "depot");
        this.depot = new Depot(d.getString("titre", "&8&lMenu &8| Vente"), Math.clamp(d.getInt("lignes", 6), 2, 6),
                DescriptionObjet.lire(d, "remplissage", "menu.yml (depot.remplissage)", valide, false, avertir),
                d.getBoolean("voiler-invendable", true), d.getStringList("lore-pile"), d.getStringList("lore-invendable"),
                Math.clamp(d.getInt("valider.colonne", 5), 1, 9), objetOu(d, "valider.objet", Material.LIME_DYE, valide, avertir),
                objetOu(d, "valider-vide.objet", Material.GRAY_DYE, valide, avertir),
                Math.clamp(d.getInt("annuler.colonne", 1), 1, 9), objetOu(d, "annuler.objet", Material.PAPER, valide, avertir));

        ConfigurationSection r = section(y, "rachat");
        this.rachat = new Rachat(r.getString("titre", "&8Rachat &7({page}/{max})"), r.getString("titre-autre", "&8Rachat de {joueur}"),
                derniereLigne(bouton(r, "precedent", "menu.yml (rachat.precedent)", 54, valide, avertir)),
                derniereLigne(bouton(r, "suivant", "menu.yml (rachat.suivant)", 54, valide, avertir)),
                derniereLigne(bouton(r, "info", "menu.yml (rachat.info)", 54, valide, avertir)),
                objetOu(r, "info-autre.objet", Material.BOOK, valide, avertir),
                derniereLigne(bouton(r, "retour", "menu.yml (rachat.retour)", 54, valide, avertir)),
                r.getStringList("lore-entree"), r.getStringList("lore-entree-autre"));

        ConfigurationSection re = section(y, "recherche");
        int lignesR = lignes(re, 6);
        this.recherche = new Recherche(re.getString("titre", "&8&lShop &8| Recherche"), lignesR,
                DescriptionObjet.lire(re, "remplissage", "menu.yml (recherche.remplissage)", valide, false, avertir),
                cases(re.getStringList("cases"), lignesR * 9, "menu.yml (recherche.cases)", avertir));
    }

    public static ConfigMenus lire(ConfigurationSection y, Predicate<Material> valide, Consumer<String> avertir) {
        return new ConfigMenus(y, valide, avertir);
    }

    private static ConfigurationSection section(ConfigurationSection y, String cle) {
        ConfigurationSection s = y.getConfigurationSection(cle);
        return s != null ? s : new MemoryConfiguration();
    }

    private static int lignes(ConfigurationSection s, int defaut) {
        return Math.clamp(s.getInt("lignes", defaut), 1, 6);
    }

    private static DescriptionObjet objetOu(ConfigurationSection s, String cle, Material defaut, Predicate<Material> valide,
                                            Consumer<String> avertir) {
        DescriptionObjet o = DescriptionObjet.lire(s, cle, "menu.yml (" + s.getCurrentPath() + "." + cle + ")", valide, false, avertir);
        return o != null ? o : DescriptionObjet.simple(defaut);
    }

    /** Boutons du rachat : seulement dans la dernière ligne (45 à 53). */
    private static Bouton derniereLigne(Bouton b) {
        return b != null && b.premiere() >= 45 && b.premiere() <= 53 ? b : null;
    }

    /** Un bouton (section) : case ou cases, objet, et ses clés d'action. Null s'il manque ou si sa case sort du menu. */
    static Bouton bouton(ConfigurationSection parent, String id, String ou, int taille, Predicate<Material> valide, Consumer<String> avertir) {
        ConfigurationSection s = parent == null ? null : parent.getConfigurationSection(id);
        if (s == null) {
            return null;
        }
        int[] cases;
        if (s.isList("cases")) {
            cases = cases(s.getStringList("cases"), taille, ou + " cases", avertir);
        } else {
            int c = s.getInt("case", -1);
            if (c == -1 && s.contains("case")) {
                // case: -1 : bouton retiré
                return null;
            }
            if (c < 0 || c >= taille) {
                avertir.accept(ou + " : case " + c + " hors du menu (0 à " + (taille - 1) + ")");
                return null;
            }
            cases = new int[]{c};
        }
        DescriptionObjet objet = DescriptionObjet.lire(s, "objet", ou, valide, false, avertir);
        if (objet == null) {
            avertir.accept(ou + " : objet absent ou inconnu, bouton ignoré");
            return null;
        }
        Cles.verifier(s, CLES_BOUTON, ou, avertir);
        String categorie = s.getString("categorie", "");
        String action = s.getString("action", "");
        if (!action.isBlank() && !action.strip().equalsIgnoreCase("recherche")) {
            avertir.accept(ou + " : action inconnue « " + action + " » (possible : recherche)");
        }
        return new Bouton(id, cases, objet, categorie.isBlank() ? null : categorie.strip().toLowerCase(java.util.Locale.ROOT),
                List.copyOf(s.getStringList("commandes")), action.isBlank() ? null : action.strip().toLowerCase(java.util.Locale.ROOT),
                "true".equalsIgnoreCase(String.valueOf(s.get("si-evenement", false)).strip()), s.getString("commande", ""),
                "aucun".equalsIgnoreCase(String.valueOf(s.get("si-evenement", "")).strip()));
    }

    /** Cases écrites en liste : nombres ou plages « 0-26 », gardées dans l'ordre, sans doublon ni case hors du menu. */
    static int[] cases(List<String> brutes, int taille, String ou, Consumer<String> avertir) {
        List<Integer> out = new ArrayList<>();
        for (String b : brutes) {
            String t = b.strip();
            try {
                int tiret = t.indexOf('-', 1);
                int de = Integer.parseInt(tiret < 0 ? t : t.substring(0, tiret).strip());
                int a = tiret < 0 ? de : Integer.parseInt(t.substring(tiret + 1).strip());
                for (int i = de; i <= a; i++) {
                    if (i >= 0 && i < taille && !out.contains(i)) {
                        out.add(i);
                    }
                }
            } catch (NumberFormatException e) {
                avertir.accept(ou + " : case illisible « " + b + " »");
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }
}
