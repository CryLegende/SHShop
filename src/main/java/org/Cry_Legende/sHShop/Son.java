package org.Cry_Legende.sHShop;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.logging.Logger;

/** Un son de config.yml : clé du jeu (ou ancien nom en capitales), volume et hauteur ; clé vide = aucun son. */
public record Son(String cle, float volume, float hauteur) {

    public static final Son AUCUN = new Son("", 0f, 1f);

    /** {son, volume, hauteur} sous « chemin » ; un son inconnu est signalé et coupé. */
    public static Son lire(ConfigurationSection c, String chemin, Logger log) {
        String nom = c.getString(chemin + ".son", "");
        if (nom == null || nom.isBlank() || nom.equalsIgnoreCase("none")) {
            return AUCUN;
        }
        String cle = nom.strip().toLowerCase(Locale.ROOT);
        if (!cle.contains(".")) {
            Sound s = NomsJeu.son(nom, log, "config.yml (" + chemin + ".son)");
            if (s == null) {
                return AUCUN;
            }
            NamespacedKey k = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).getKey(s);
            if (k == null) {
                return AUCUN;
            }
            cle = k.asString();
        } else {
            NamespacedKey k = NamespacedKey.fromString(cle);
            if (k == null) {
                log.warning("config.yml (" + chemin + ".son) : « " + nom + " » n'est pas une clé de son, aucun son joué");
                return AUCUN;
            }
            // un son d'un pack de ressources n'est pas au registre du jeu : joué tel quel
            if (k.getNamespace().equals(NamespacedKey.MINECRAFT)
                    && RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).get(k) == null) {
                log.warning("config.yml (" + chemin + ".son) : le jeu n'a pas de son « " + nom + " »");
            }
        }
        return new Son(cle, (float) c.getDouble(chemin + ".volume", 1.0), (float) c.getDouble(chemin + ".hauteur", 1.0));
    }

    public void jouer(Player p) {
        if (!cle.isEmpty() && p != null) {
            p.playSound(p, cle, volume, hauteur);
        }
    }
}
