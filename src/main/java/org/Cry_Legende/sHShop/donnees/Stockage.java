package org.Cry_Legende.sHShop.donnees;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Fichiers de données (dossier donnees/) : écrits d'un coup (fichier voisin puis remplacement), jamais à moitié. */
public final class Stockage {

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

    /** Le fichier lu, ou null s'il n'existe pas ; illisible : signalé, et null. */
    public static YamlConfiguration lire(File fichier, Logger log) {
        if (!fichier.isFile()) {
            return null;
        }
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(fichier);
            return y;
        } catch (Exception e) {
            log.severe(fichier.getName() + " illisible : " + e.getMessage());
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
