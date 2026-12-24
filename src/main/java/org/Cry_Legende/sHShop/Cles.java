package org.Cry_Legende.sHShop;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Les clés d'une entrée de contenu (un article, un bouton, un évènement, un bâton…) : une clé que la boutique ne lit pas,
 * presque toujours une faute de frappe, est dite au staff au lieu de passer en silence.
 */
public final class Cles {

    private Cles() {
    }

    /**
     * Le nombre écrit sous cette clé, {@code defaut} si elle manque. Un nombre entre guillemets est lu quand même, un texte
     * illisible compte comme absent : les deux sont dits au staff.
     */
    public static double nombre(ConfigurationSection s, String cle, double defaut, String ou, Consumer<String> avertir) {
        Object v = s.get(cle);
        if (v == null) {
            return defaut;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        try {
            double d = Double.parseDouble(String.valueOf(v).replaceAll("[\\s\\u00A0\\u202F]", "").replace(',', '.'));
            avertir.accept(ou + " : " + cle + " écrit en texte (« " + v + " »), lu " + d + " ; l'écrire sans guillemets");
            return d;
        } catch (NumberFormatException e) {
            avertir.accept(ou + " : " + cle + " illisible (« " + v + " »), ignoré");
            return defaut;
        }
    }

    /** Avertit pour chaque clé de la section qui n'est pas parmi {@code connues}. */
    public static void verifier(ConfigurationSection s, List<String> connues, String ou, Consumer<String> avertir) {
        verifier(s.getKeys(false), connues, ou, avertir);
    }

    /** Pareil pour une entrée de liste ({@code - permission: …}). */
    public static void verifier(Collection<?> cles, List<String> connues, String ou, Consumer<String> avertir) {
        for (Object cle : cles) {
            if (!connues.contains(String.valueOf(cle))) {
                avertir.accept(ou + " : « " + cle + " » n'est pas une option (possibles : " + String.join(", ", connues) + ")");
            }
        }
    }
}
