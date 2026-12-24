package org.Cry_Legende.sHShop;

import org.Cry_Legende.socle.FichierYaml;

import java.nio.charset.CharacterCodingException;

/**
 * Pourquoi un fichier lu sans le socle (une catégorie, un fichier de données) ne se lit pas, dit comme lui : « nom, ligne
 * 12 : un guillemet ouvert et jamais refermé ».
 */
public final class ErreurYaml {

    private ErreurYaml() {
    }

    /** {@code texte} : ce qui a été lu, ou null si la lecture du fichier elle-même a échoué. */
    public static String dire(String fichier, String texte, Exception erreur) {
        if (erreur instanceof CharacterCodingException) {
            return fichier + " : pas enregistré en UTF-8, ses accents sont illisibles";
        }
        if (texte != null) {
            try {
                FichierYaml.lire(fichier, texte);
            } catch (FichierYaml.Illisible e) {
                return e.getMessage();
            }
        }
        return fichier + " : " + erreur.getMessage();
    }
}
