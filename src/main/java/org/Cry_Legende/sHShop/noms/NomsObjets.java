package org.Cry_Legende.sHShop.noms;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Noms du jeu dans une langue (assets/noms.yml en français, assets/noms-anglais.yml en anglais, générés depuis les
 * fichiers du client) : objets et blocs, enchantements, effets, créatures, potions. Le serveur calcule ainsi lui-même le
 * texte des étiquettes et sait où le couper ; la recherche d'objets connaît les deux langues.
 */
public final class NomsObjets {

    private final Map<String, Map<String, String>> tables;

    private NomsObjets(Map<String, Map<String, String>> tables) {
        this.tables = tables;
    }

    public static NomsObjets charger(Reader lecteur) {
        return charger(lecteur, null);
    }

    /** corrections : tables de noms (« objets », « enchantements »…) qui passent avant celles du fichier, ou null. */
    public static NomsObjets charger(Reader lecteur, ConfigurationSection corrections) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('|');
        try {
            yaml.load(lecteur);
        } catch (Exception e) {
            throw new IllegalArgumentException("noms.yml illisible : " + e.getMessage(), e);
        }
        Map<String, Map<String, String>> tables = new HashMap<>();
        lireTables(yaml, tables);
        if (corrections != null) {
            lireTables(corrections, tables);
        }
        Map<String, Map<String, String>> figees = new HashMap<>();
        tables.forEach((nom, table) -> figees.put(nom, Map.copyOf(table)));
        return new NomsObjets(Map.copyOf(figees));
    }

    private static void lireTables(ConfigurationSection source, Map<String, Map<String, String>> tables) {
        for (String section : source.getKeys(false)) {
            ConfigurationSection s = source.getConfigurationSection(section);
            if (s == null) {
                continue;
            }
            Map<String, String> table = tables.computeIfAbsent(section, k -> new HashMap<>());
            for (String cle : s.getKeys(false)) {
                String valeur = s.getString(cle);
                if (valeur != null) {
                    table.put(cle, valeur);
                }
            }
        }
    }

    private String lire(String table, String cle) {
        Map<String, String> t = this.tables.get(table);
        return t == null ? null : t.get(cle);
    }

    /** Une table entière (« objets », « enchantements »…), vide si elle manque. */
    Map<String, String> table(String nom) {
        return this.tables.getOrDefault(nom, Map.of());
    }

    /** Nom d'un objet ou d'un bloc par son identifiant (« dirt »), ou null. */
    public String objet(String id) {
        return lire("objets", id);
    }

    public String enchantement(String id) {
        return lire("enchantements", id);
    }

    public String effet(String id) {
        return lire("effets", id);
    }

    public String creature(String id) {
        return lire("creatures", id);
    }

    /** « potion », « splash_potion », « lingering_potion » ou « tipped_arrow » suivi du type de potion (« swiftness »). */
    public String potion(String genre, String type) {
        return lire("potions", genre + "." + type);
    }
}
