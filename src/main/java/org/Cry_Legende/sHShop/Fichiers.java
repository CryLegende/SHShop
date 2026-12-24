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
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Tous les fichiers de réglages et de contenu, lus ensemble. Un fichier illisible fait échouer la lecture entière en le
 * nommant : au rechargement, l'ancienne configuration reste en place.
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
     * Lit tout. {@code demarrage} : une catégorie illisible est seulement sautée (signalée) ; au rechargement elle fait
     * échouer la lecture.
     */
    public static Fichiers lire(SHShop plugin, boolean demarrage) throws Erreur {
        List<String> avert = new ArrayList<>();
        YamlConfiguration config = charger(plugin, "config.yml", "recherche.synonymes");
        Reglages reglages = Reglages.lire(config, plugin.getLogger());
        Textes textes = new Textes(charger(plugin, "messages.yml"));
        ConfigMenus menus = ConfigMenus.lire(charger(plugin, "menu.yml", "principal.boutons"), Fichiers::objetValide, avert::add);
        YamlConfiguration evt = charger(plugin, "evenements.yml", "evenements");
        Evenements evenements = Evenements.lire(evt, reglages.fuseau, Fichiers::tag, avert::add);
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
        ConfigBatons batons = ConfigBatons.lire(charger(plugin, "batons.yml", "batons"), plugin.getLogger(), avert::add,
                Fichiers::objetValide, Material::isBlock);
        return new Fichiers(config, reglages, textes, menus, evenements, r.catalogue(), batons, List.copyOf(avert));
    }

    private static YamlConfiguration charger(SHShop plugin, String nom, String... contenus) throws Erreur {
        try {
            return FichierConfig.charger(plugin, nom, contenus);
        } catch (IOException | InvalidConfigurationException e) {
            Throwable c = e instanceof InvalidConfigurationException && e.getCause() != null ? e.getCause() : e;
            String m = String.valueOf(c.getMessage());
            int ligne = m.indexOf('\n');
            throw new Erreur(nom, ligne < 0 ? m : m.substring(0, ligne));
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
