package org.Cry_Legende.sHShop.noms;

import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.logging.Level;

/** Noms français et anglais des objets (assets/noms.yml et assets/noms-anglais.yml), remplacés d'un bloc quand ils sont refaits. */
public final class Noms {

    private volatile NomsObjets francais;
    private volatile NomsObjets anglais;

    /** Lit les fichiers en place ; un fichier illisible laisse le nom tiré de l'identifiant. */
    public void charger(JavaPlugin plugin) {
        Path dossier = FichiersDuJeu.dossier(plugin);
        francais = lire(plugin, dossier.resolve("noms.yml"));
        anglais = lire(plugin, dossier.resolve("noms-anglais.yml"));
    }

    private static NomsObjets lire(JavaPlugin plugin, Path fichier) {
        if (!Files.isRegularFile(fichier)) {
            return null;
        }
        try (Reader r = Files.newBufferedReader(fichier, StandardCharsets.UTF_8)) {
            return NomsObjets.charger(r);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, fichier.getFileName() + " illisible : " + e.getMessage());
            return null;
        }
    }

    /** Nom français de l'objet (« Pierre »), ou son identifiant mis en forme s'il manque. */
    public String francais(Material m) {
        NomsObjets n = francais;
        String nom = n == null ? null : n.objet(id(m));
        return nom != null ? nom : capitaliser(m);
    }

    /** Nom anglais de l'objet (« Stone »), ou son identifiant mis en forme s'il manque. */
    public String anglais(Material m) {
        NomsObjets n = anglais;
        String nom = n == null ? null : n.objet(id(m));
        return nom != null ? nom : capitaliser(m);
    }

    public static String id(Material m) {
        return m.name().toLowerCase(Locale.ROOT);
    }

    /** « COOKED_CHICKEN » → « Cooked Chicken ». */
    public static String capitaliser(Material m) {
        StringBuilder b = new StringBuilder();
        for (String mot : m.name().toLowerCase(Locale.ROOT).split("_")) {
            if (mot.isEmpty()) {
                continue;
            }
            if (!b.isEmpty()) {
                b.append(' ');
            }
            b.append(Character.toUpperCase(mot.charAt(0))).append(mot.substring(1));
        }
        return b.toString();
    }
}
