package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.sHShop.ErreurYaml;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Fichiers de données (dossier donnees/) : écrits d'un coup (fichier voisin puis remplacement), jamais à moitié. */
public final class Stockage {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private Stockage() {
    }

    /** Écrit le fichier ; faux (et une ligne dans la console) si l'écriture a échoué. */
    public static boolean ecrire(File fichier, YamlConfiguration yaml, Logger log) {
        File dossier = fichier.getParentFile();
        if (dossier != null && !dossier.exists() && !dossier.mkdirs()) {
            log.severe(fichier.getName() + " non écrit : dossier " + dossier + " impossible à créer");
            return false;
        }
        File tmp = new File(dossier, fichier.getName() + ".tmp");
        try {
            yaml.save(tmp);
            Files.move(tmp.toPath(), fichier.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            log.log(Level.SEVERE, fichier.getName() + " non écrit", e);
            return false;
        }
    }

    /**
     * Le fichier lu, ou null s'il n'existe pas. Illisible : null aussi, et le fichier est gardé de côté sous un autre nom
     * (« .illisible-<date> »), sinon la prochaine écriture l'effacerait avec tout ce qu'il contient.
     */
    public static YamlConfiguration lire(File fichier, Logger log) {
        if (!fichier.isFile()) {
            return null;
        }
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(fichier);
            return y;
        } catch (Exception e) {
            File cote = new File(fichier.getParentFile(), fichier.getName() + ".illisible-" + LocalDateTime.now().format(DATE));
            String suite;
            try {
                Files.move(fichier.toPath(), cote.toPath());
                suite = "gardé de côté sous le nom " + cote.getName() + ". Le corriger et lui rendre son nom, serveur arrêté, rend ses données.";
            } catch (IOException ex) {
                suite = "impossible à garder de côté (" + ex.getMessage() + ") : le copier avant qu'il soit récrit.";
            }
            log.severe(fichier.getPath() + " illisible (" + ErreurYaml.resume(e) + "), " + suite);
            return null;
        }
    }

    /** Fichier de reprise traité : renommé en « .importe » pour ne pas être repris une seconde fois. */
    public static void marquerImporte(File fichier, Logger log) {
        File cible = new File(fichier.getParentFile(), fichier.getName() + ".importe");
        try {
            Files.move(fichier.toPath(), cible.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warning(fichier.getName() + " repris mais non renommé (" + e.getMessage() + ") : le renommer à la main");
        }
    }
}
