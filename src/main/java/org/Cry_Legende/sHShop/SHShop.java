package org.Cry_Legende.sHShop;

import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class SHShop extends JavaPlugin {

    private volatile Fichiers fichiers;

    @Override
    public void onEnable() {
        declarerPermissions();
        exemples();
        try {
            fichiers = Fichiers.lire(this, true);
        } catch (Fichiers.Erreur e) {
            getLogger().severe(e.fichier + " illisible, plugin désactivé : " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        avertir(fichiers.avertissements());
        PluginCommand admin = Objects.requireNonNull(getCommand("shshop"));
        admin.setExecutor((s, c, l, a) -> {
            if (a.length == 1 && a[0].equalsIgnoreCase("reload") && s.hasPermission("shshop.admin.reload")) {
                recharger(s);
            }
            return true;
        });
        getLogger().info(fichiers.catalogue().categories().size() + " catégorie(s), " + fichiers.catalogue().articles().size() + " article(s).");
    }

    /** Premier démarrage : les catégories d'exemple du jar. */
    private void exemples() {
        File dossier = new File(getDataFolder(), "categories");
        if (!dossier.exists()) {
            for (String f : List.of("blocs.yml", "agriculture.yml")) {
                saveResource("categories/" + f, false);
            }
        }
    }

    void recharger(CommandSender s) {
        Fichiers avant = fichiers;
        try {
            Fichiers f = Fichiers.lire(this, false);
            fichiers = f;
            avertir(f.avertissements());
            f.textes().envoyer(s, "admin.reload-ok", "categories", String.valueOf(f.catalogue().categories().size()),
                    "articles", String.valueOf(f.catalogue().articles().size()), "evenements", String.valueOf(f.evenements().liste().size()),
                    "avertissements", f.avertissements().isEmpty() ? "" : f.textes().texte("admin.reload-avertissements", "n",
                            String.valueOf(f.avertissements().size())));
        } catch (Fichiers.Erreur e) {
            avant.textes().envoyer(s, "admin.reload-erreur", "fichier", e.fichier, "erreur", e.getMessage());
        }
    }

    private void avertir(List<String> avertissements) {
        for (String a : avertissements) {
            getLogger().warning(a);
        }
    }

    /** Un premier chargement à chaud ne déclare pas les permissions de plugin.yml : elles le sont ici. */
    private void declarerPermissions() {
        PluginManager pm = getServer().getPluginManager();
        for (Permission p : getPluginMeta().getPermissions()) {
            if (pm.getPermission(p.getName()) == null) {
                pm.addPermission(p);
            }
        }
    }

    public Fichiers fichiers() {
        return fichiers;
    }

    static String minuscule(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
