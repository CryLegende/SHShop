package org.Cry_Legende.sHShop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Textes de messages.yml. Le fichier du jar sert de valeurs par défaut : une clé absente du fichier du serveur garde le
 * texte du jar, une valeur vide posée exprès reste muette. Codes &amp; et &amp;#rrggbb, {prefixe} = préfixe de la boutique,
 * [/commande] devient cliquable.
 */
public final class Textes {

    public static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&').hexCharacter('#').hexColors().build();
    private static final Pattern COMMANDE = Pattern.compile("\\[(/[^\\[\\]]+)]");

    private final YamlConfiguration fichier;
    private final String prefixe;

    public Textes(YamlConfiguration fichier) {
        this.fichier = fichier;
        this.prefixe = fichier.getString("prefixe", "");
    }

    /** Le texte de « cle » avec {prefixe} et les remplacements {nom} (paires nom, valeur), vide si absent. */
    public String texte(String cle, String... remplacements) {
        String texte = fichier.getString(cle);
        return texte == null ? "" : remplacer(texte.replace("{prefixe}", prefixe), remplacements);
    }

    /** Les lignes de « cle » (liste, ou un seul texte) avec les remplacements. */
    public List<String> lignes(String cle, String... remplacements) {
        List<String> brutes = fichier.isList(cle) ? fichier.getStringList(cle)
                : fichier.getString(cle) == null ? List.of() : List.of(fichier.getString(cle));
        List<String> out = new ArrayList<>(brutes.size());
        for (String l : brutes) {
            out.add(remplacer(l.replace("{prefixe}", prefixe), remplacements));
        }
        return out;
    }

    public static String remplacer(String texte, String... remplacements) {
        String t = texte;
        for (int i = 0; i + 1 < remplacements.length; i += 2) {
            t = t.replace("{" + remplacements[i] + "}", remplacements[i + 1]);
        }
        return t;
    }

    /**
     * Un texte écrit par un joueur, prêt à être posé dans un titre, une description ou un message : sans %, &, §, crochets ni
     * accolades. Il ne passe jamais par PlaceholderAPI, ne colore rien et ne fabrique ni commande cliquable ni variable.
     */
    public static String nettoyer(String texteJoueur) {
        if (texteJoueur == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(texteJoueur.length());
        for (int i = 0; i < texteJoueur.length(); i++) {
            char c = texteJoueur.charAt(i);
            if (c != '%' && c != '&' && c != '§' && c != '[' && c != ']' && c != '{' && c != '}') {
                b.append(c);
            }
        }
        return b.toString();
    }

    /** Envoie « cle » dans le chat ; un message vide n'est pas envoyé. */
    public void envoyer(CommandSender a, String cle, String... remplacements) {
        String texte = texte(cle, remplacements);
        if (!texte.isEmpty()) {
            a.sendMessage(chat(texte));
        }
    }

    /** Un message de chat : couleurs, et chaque [/commande] devient la commande cliquable (sans les crochets). */
    public static Component chat(String texte) {
        Component c = LEGACY.deserialize(texte);
        if (texte.indexOf('[') < 0) {
            return c;
        }
        return c.replaceText(TextReplacementConfig.builder().match(COMMANDE).replacement((r, b) -> {
            String commande = r.group(1);
            return b.content(commande).clickEvent(ClickEvent.runCommand(commande));
        }).build());
    }

    /** Un texte d'objet (nom, ligne de description) : couleurs, jamais en italique. */
    public static Component objet(String texte) {
        return LEGACY.deserialize(texte).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> objets(List<String> lignes) {
        List<Component> out = new ArrayList<>(lignes.size());
        for (String l : lignes) {
            out.add(objet(l));
        }
        return out;
    }
}
