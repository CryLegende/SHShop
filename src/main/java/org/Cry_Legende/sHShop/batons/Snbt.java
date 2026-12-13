package org.Cry_Legende.sHShop.batons;

/**
 * Lecture d'une valeur à la racine des données d'un objet ({@code minecraft:custom_data}) dans le texte des composants
 * d'un objet ({@code ItemMeta#getAsComponentString}, écrit en SNBT). Seules les clés du premier niveau sont lues :
 * un texte de description qui contiendrait le même mot ne compte pas.
 */
final class Snbt {

    private static final String DONNEES = "minecraft:custom_data=";

    private Snbt() {
    }

    /** Valeur de {@code cle} au premier niveau des données, sans guillemets ; null si elle n'y est pas. */
    static String cleDesDonnees(String composants, String cle) {
        if (composants == null) return null;
        int debut = composants.indexOf(DONNEES + "{");
        if (debut < 0) return null;
        int p = debut + DONNEES.length() + 1;
        int n = composants.length();
        while (p < n) {
            p = blancs(composants, p);
            if (p >= n || composants.charAt(p) == '}') return null;
            String nom;
            char c = composants.charAt(p);
            if (c == '"' || c == '\'') {
                int fin = finChaine(composants, p);
                if (fin < 0) return null;
                nom = sansEchappement(composants.substring(p + 1, fin));
                p = fin + 1;
            } else {
                int fin = p;
                while (fin < n && composants.charAt(fin) != ':') fin++;
                nom = composants.substring(p, fin).strip();
                p = fin;
            }
            p = blancs(composants, p);
            if (p >= n || composants.charAt(p) != ':') return null;
            p = blancs(composants, p + 1);
            int finValeur = finValeur(composants, p);
            if (finValeur < 0) return null;
            if (nom.equals(cle)) {
                String v = composants.substring(p, finValeur).strip();
                if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'')) return sansEchappement(v.substring(1, v.length() - 1));
                return v;
            }
            p = blancs(composants, finValeur);
            if (p < n && composants.charAt(p) == ',') {
                p++;
                continue;
            }
            return null;
        }
        return null;
    }

    private static int blancs(String s, int p) {
        while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++;
        return p;
    }

    /** Position du guillemet fermant la chaîne ouverte en {@code p}, -1 si elle ne se ferme pas. */
    private static int finChaine(String s, int p) {
        char guillemet = s.charAt(p);
        for (int q = p + 1; q < s.length(); q++) {
            char c = s.charAt(q);
            if (c == '\\') q++;
            else if (c == guillemet) return q;
        }
        return -1;
    }

    /** Position juste après la valeur qui commence en {@code p} (texte, nombre, liste ou bloc), -1 si elle ne finit pas. */
    private static int finValeur(String s, int p) {
        if (p >= s.length()) return -1;
        char c = s.charAt(p);
        if (c == '"' || c == '\'') {
            int fin = finChaine(s, p);
            return fin < 0 ? -1 : fin + 1;
        }
        int profondeur = 0;
        for (int q = p; q < s.length(); q++) {
            char d = s.charAt(q);
            if (d == '"' || d == '\'') {
                q = finChaine(s, q);
                if (q < 0) return -1;
            } else if (d == '{' || d == '[') {
                profondeur++;
            } else if (d == '}' || d == ']') {
                if (profondeur == 0) return q;
                profondeur--;
            } else if (d == ',' && profondeur == 0) {
                return q;
            }
        }
        return -1;
    }

    private static String sansEchappement(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) c = s.charAt(++i);
            b.append(c);
        }
        return b.toString();
    }
}
