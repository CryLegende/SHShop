package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.batons.ConfigBatons;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.catalogue.ChargeurCatalogue;
import org.Cry_Legende.sHShop.menus.ConfigMenus;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Tous les fichiers de réglages et de contenu, lus ensemble. Au rechargement, un fichier illisible fait échouer la lecture
 * entière en le nommant : l'ancienne configuration reste en place. Au démarrage, la boutique ouvre quand même (sauf sans
 * config.yml) : la copie livrée remplace des textes ou des menus illisibles, des évènements ou des bâtons illisibles sont
 * absents jusqu'à ce que le fichier soit corrigé.
 */
public record Fichiers(YamlConfiguration config, Reglages reglages, Textes textes, ConfigMenus menus, Evenements evenements,
                       Catalogue catalogue, ConfigBatons batons, List<String> avertissements) {

    /** Un fichier qui n'a pas pu être lu. */
    public static final class Erreur extends Exception {
        public final String fichier;

        public Erreur(String fichier, String message) {
            super(message);
            this.fichier = fichier;
        }
    }

    /** Les objets acceptés dans les configs : un objet du jeu, pas de l'air. */
    public static boolean objetValide(Material m) {
        return m.isItem() && !m.isAir();
    }

    /**
     * Lit tout. {@code demarrage} : un fichier illisible (une catégorie comprise) est signalé et la boutique s'en passe ;
     * au rechargement il fait échouer la lecture.
     */
    public static Fichiers lire(SHShop plugin, boolean demarrage) throws Erreur {
        List<String> avert = new ArrayList<>();
        YamlConfiguration config = charger(plugin, "config.yml", "recherche.synonymes");
        Reglages reglages = Reglages.lire(config, plugin.getLogger());
        Textes textes = new Textes(ouCopie(plugin, demarrage, "messages.yml", "evenement.sans-bonus"));
        ConfigMenus menus = ConfigMenus.lire(ouCopie(plugin, demarrage, "menu.yml", ConfigMenus.CONTENUS), Fichiers::objetValide, avert::add);
        YamlConfiguration evt = ouRien(plugin, demarrage, "evenements.yml", "evenements");
        Evenements evenements = evt == null ? Evenements.INCONNUS : Evenements.lire(evt, reglages.fuseau, Fichiers::tag, avert::add);
        File dossier = new File(plugin.getDataFolder(), "categories");
        ChargeurCatalogue.Resultat r = ChargeurCatalogue.charger(dossier, reglages.comparaison, Fichiers::objetValide);
        if (!r.erreurs().isEmpty()) {
            if (!demarrage) {
                String e = r.erreurs().getFirst();
                int i = e.indexOf(" : ");
                throw new Erreur(i < 0 ? "categories" : e.substring(0, i), i < 0 ? e : e.substring(i + 3));
            }
            for (String e : r.erreurs()) {
                plugin.getLogger().severe(e + " : catégorie non chargée");
            }
        }
        avert.addAll(r.avertissements());
        ciblesInconnues(menus, evenements, r.catalogue(), avert);
        YamlConfiguration bat = ouRien(plugin, demarrage, "batons.yml", "batons");
        ConfigBatons batons = ConfigBatons.lire(bat == null ? new YamlConfiguration() : bat, plugin.getLogger(), avert::add,
                Fichiers::objetValide, Material::isBlock);
        return new Fichiers(config, reglages, textes, menus, evenements, r.catalogue(), batons, List.copyOf(avert));
    }

    /** Un bouton du menu principal ou un évènement qui vise une catégorie ou un article absent ne ferait rien, sans le dire. */
    static void ciblesInconnues(ConfigMenus menus, Evenements evenements, Catalogue c, List<String> avert) {
        for (ConfigMenus.Bouton b : menus.principal.boutons()) {
            if (b.categorie() != null && c.categorie(b.categorie()) == null) {
                avert.add("menu.yml (principal.boutons." + b.id() + ") : pas de fichier categories/" + b.categorie() + ".yml");
            }
        }
        for (Evenements.EvenementPrix e : evenements.liste()) {
            for (String categorie : e.categories()) {
                if (c.categorie(categorie) == null) {
                    avert.add("evenements.yml (" + e.id() + ") : pas de fichier categories/" + categorie + ".yml");
                }
            }
            for (String article : e.articles()) {
                if (c.article(article) == null) {
                    avert.add("evenements.yml (" + e.id() + ") : article inconnu « " + article + " » (<categorie>:<id de l'article>)");
                }
            }
        }
    }

    /** Le fichier ; illisible au démarrage : la copie livrée avec le plugin. */
    private static YamlConfiguration ouCopie(SHShop plugin, boolean demarrage, String nom, String... contenus) throws Erreur {
        try {
            return charger(plugin, nom, contenus);
        } catch (Erreur e) {
            if (!demarrage) {
                throw e;
            }
            signaler(plugin, e, "sa copie livrée avec le plugin le remplace");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(
                    Objects.requireNonNull(plugin.getResource(nom)), StandardCharsets.UTF_8));
        }
    }

    /** Le fichier ; illisible au démarrage : null (des exemples ne doivent jamais passer pour les vrais prix). */
    private static YamlConfiguration ouRien(SHShop plugin, boolean demarrage, String nom, String... contenus) throws Erreur {
        try {
            return charger(plugin, nom, contenus);
        } catch (Erreur e) {
            if (!demarrage) {
                throw e;
            }
            signaler(plugin, e, "la boutique fait sans");
            return null;
        }
    }

    private static void signaler(SHShop plugin, Erreur e, String suite) {
        plugin.getLogger().severe(e.fichier + " illisible (" + e.getMessage() + ") : " + suite
                + ". Corrigez-le, puis /shshop reload.");
    }

    private static YamlConfiguration charger(SHShop plugin, String nom, String... contenus) throws Erreur {
        try {
            YamlConfiguration fichier = FichierConfig.charger(plugin, nom, contenus);
            sansExemples(fichier, contenus);
            return fichier;
        } catch (IOException | InvalidConfigurationException e) {
            throw new Erreur(nom, ErreurYaml.resume(e));
        }
    }

    /**
     * Une section de contenu écrite dans le fichier du serveur se lit telle quelle : un exemple du jar qui porte le même nom
     * n'y complète rien (un bouton dont le staff a retiré la commande ne la garde pas). Un segment « * » vaut toute clé.
     */
    static void sansExemples(YamlConfiguration fichier, String... contenus) {
        Configuration jar = fichier.getDefaults();
        if (jar == null) {
            return;
        }
        for (String chemin : jar.getKeys(true)) {
            for (String c : contenus) {
                if (chemin.matches(c.replace(".", "\\.").replace("*", "[^.]+")) && fichier.isSet(chemin)) {
                    jar.set(chemin, null);
                }
            }
        }
    }

    /** Les matériaux d'un tag d'objets du jeu (« #minecraft:logs »), vide s'il est inconnu. */
    static Set<Material> tag(String nom) {
        String t = nom.startsWith("#") ? nom.substring(1) : nom;
        NamespacedKey cle = NamespacedKey.fromString(t.toLowerCase(Locale.ROOT));
        if (cle == null) {
            return Set.of();
        }
        Tag<Material> tag = Bukkit.getTag(Tag.REGISTRY_ITEMS, cle, Material.class);
        return tag == null ? Set.of() : Set.copyOf(tag.getValues());
    }
}
