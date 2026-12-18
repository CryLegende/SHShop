package org.Cry_Legende.sHShop;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le nom d'un joueur sans jamais lire son fichier de joueur. {@link OfflinePlayer#getName()} d'un joueur hors ligne lit
 * et décompresse son fichier sur le fil qui l'appelle (le fil principal pour une vente automatique de coffre) : ici, le
 * joueur en ligne, sinon un nom déjà vu, sinon le cache des profils du serveur (les joueurs venus récemment), sinon « ? ».
 * Utilisable depuis n'importe quel fil.
 */
final class NomsJoueurs {

    static final String INCONNU = "?";

    /** Les noms vus depuis le démarrage : un joueur reparti depuis longtemps garde son nom. */
    private static final Map<UUID, String> VUS = new ConcurrentHashMap<>();

    private NomsJoueurs() {
    }

    static String nom(OfflinePlayer joueur) {
        if (joueur == null) {
            return INCONNU;
        }
        UUID id = joueur.getUniqueId();
        Player p = joueur.getPlayer();
        if (p != null) {
            String n = p.getName();
            VUS.put(id, n);
            return n;
        }
        String n = VUS.get(id);
        if (n != null) {
            return n;
        }
        PlayerProfile profil = Bukkit.createProfile(id);
        profil.completeFromCache();
        n = profil.getName();
        if (n == null || n.isEmpty()) {
            return INCONNU;
        }
        VUS.put(id, n);
        return n;
    }
}
