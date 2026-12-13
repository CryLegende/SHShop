package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHLogs.api.SHLogsAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Une ligne par vente au bâton dans les fichiers du staff : SHLogs (plugins/SHLogs/SHShop/&lt;mois&gt;/&lt;fichier&gt;), sinon la console. */
final class JournalBatons {

    private JournalBatons() {
    }

    static void ecrire(Plugin plugin, String fichier, String ligne) {
        if (fichier.isEmpty()) {
            return;
        }
        if (Bukkit.getPluginManager().isPluginEnabled("SHLogs")) {
            try {
                if (AvecSHLogs.log(plugin, fichier, ligne)) {
                    return;
                }
            } catch (LinkageError ignored) {
                // SHLogs d'une autre version : console
            }
        }
        plugin.getLogger().info(ligne);
    }

    /** Seule classe qui touche à SHLogs : chargée seulement quand SHLogs est là. */
    private static final class AvecSHLogs {
        static boolean log(Plugin plugin, String fichier, String ligne) {
            return SHLogsAPI.log(plugin, fichier, ligne);
        }
    }
}
