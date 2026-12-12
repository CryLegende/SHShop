package org.Cry_Legende.sHShop.menus;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/** Accès des tests aux lectures internes de menu.yml. */
public final class ConfigMenusAcces {

    private ConfigMenusAcces() {
    }

    public static ConfigMenus.Bouton bouton(ConfigurationSection parent, List<String> avertissements) {
        return ConfigMenus.bouton(parent, "x", "test", 54, m -> true, avertissements::add);
    }
}
