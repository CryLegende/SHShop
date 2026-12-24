package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.socle.Ecriture;
import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Fichiers de données (dossier donnees/) : écrits d'un coup, jamais à moitié, et jamais effacés parce qu'ils ne se lisent pas. */
public final class Stockage {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private Stockage() {
    }

    /** Écrit le fichier ; faux (et une ligne dans la console) si l'écriture a échoué. */
    public static boolean ecrire(File fichier, YamlConfiguration yaml, Logger log) {
        try {
            Ecriture.ecrire(fichier.toPath(), yaml.saveToString());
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
        try {
            return FichierConfig.lire(fichier.toPath());
        } catch (IOException | InvalidConfigurationException e) {
            File cote = new File(fichier.getParentFile(), fichier.getName() + ".illisible-" + LocalDateTime.now().format(DATE));
            String suite;
            try {
                Files.move(fichier.toPath(), cote.toPath());
                suite = "Gardé de côté : " + cote.getPath() + ". Le corriger et lui rendre son nom, serveur arrêté, rend ses données.";
            } catch (IOException ex) {
                suite = "Impossible à garder de côté (" + ex.getMessage() + ") : le copier avant qu'il soit récrit.";
            }
            log.severe(e.getMessage() + ". " + suite);
            return null;
        }
    }
}
