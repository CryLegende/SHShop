package org.Cry_Legende.sHShop;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.Cry_Legende.socle.Variables;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Seule classe qui touche à PlaceholderAPI : jamais chargée sans lui. */
final class LienPapi {

    private LienPapi() {
    }

    /** Pour un texte qui s'affiche. Les couleurs des autres plugins s'écrivent comme les nôtres, {@link Textes} ne lit que « & ». */
    static String remplir(Player p, String texte) {
        return Variables.afficher(p, texte).replace('§', '&');
    }

    /** Enregistre %shshop_…% ; l'extension est gardée au rechargement de PlaceholderAPI. */
    static Object enregistrer(SHShop plugin, Placeholders placeholders) {
        Expansion e = new Expansion(plugin, placeholders);
        e.register();
        return e;
    }

    static void retirer(Object expansion) {
        if (expansion instanceof Expansion e) {
            e.unregister();
        }
    }

    private static final class Expansion extends PlaceholderExpansion {
        private final SHShop plugin;
        private final Placeholders placeholders;

        Expansion(SHShop plugin, Placeholders placeholders) {
            this.plugin = plugin;
            this.placeholders = placeholders;
        }

        @Override
        public @NotNull String getIdentifier() {
            return "shshop";
        }

        @Override
        public @NotNull String getAuthor() {
            return "Cry_Legende";
        }

        @Override
        public @NotNull String getVersion() {
            return plugin.getPluginMeta().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer joueur, @NotNull String params) {
            return placeholders.valeur(joueur, params);
        }
    }
}
