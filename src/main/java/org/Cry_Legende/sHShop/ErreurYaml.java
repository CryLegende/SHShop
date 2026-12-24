package org.Cry_Legende.sHShop;

import org.yaml.snakeyaml.error.MarkedYAMLException;

import java.nio.charset.CharacterCodingException;

/** Pourquoi un fichier YAML ne se lit pas, en une ligne pour le staff : l'endroit, puis ce qui ne va pas. */
public final class ErreurYaml {

    private ErreurYaml() {
    }

    public static String resume(Throwable erreur) {
        for (Throwable c = erreur; c != null; c = c.getCause()) {
            if (c instanceof MarkedYAMLException m && m.getProblemMark() != null) {
                return "ligne " + (m.getProblemMark().getLine() + 1) + " : " + m.getProblem();
            }
            if (c instanceof CharacterCodingException) {
                return "le fichier n'est pas enregistré en UTF-8 (accents illisibles)";
            }
        }
        String m = String.valueOf(erreur.getMessage());
        int fin = m.indexOf('\n');
        return fin < 0 ? m : m.substring(0, fin);
    }
}
