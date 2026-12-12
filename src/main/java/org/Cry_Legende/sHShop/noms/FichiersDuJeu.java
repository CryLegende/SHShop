package org.Cry_Legende.sHShop.noms;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Les fichiers de plugins/SHShop/assets/ : noms français et anglais des objets, tirés des fichiers du jeu de la version du
 * serveur (fichier « version » du dossier). Quand le serveur change de version du jeu, le plugin les refait tout seul en
 * arrière-plan : français téléchargé chez Mojang (empreinte vérifiée), anglais lu dans le serveur. En attendant, ou si
 * Mojang ne répond pas, il garde ceux qu'il a (nouvel essai au démarrage suivant). Le jar en livre une copie pour le
 * premier démarrage.
 */
public final class FichiersDuJeu {

    public static final List<String> FICHIERS = List.of("noms.yml", "noms-anglais.yml");
    private static final String NE_PAS_MODIFIER = "# Refait par le plugin quand le serveur change de version du jeu : ne pas modifier.\n";

    private FichiersDuJeu() {
    }

    public static Path dossier(JavaPlugin plugin) {
        return plugin.getDataFolder().toPath().resolve("assets");
    }

    public static String versionDuServeur() {
        return Bukkit.getMinecraftVersion();
    }

    /** Au démarrage, avant la lecture : un dossier sans version (ou à qui il manque un fichier) reçoit les copies du jar. */
    public static void preparer(JavaPlugin plugin) throws IOException {
        Path dossier = dossier(plugin);
        boolean manque = JeuMojang.versionEnPlace(dossier) == null;
        for (String f : FICHIERS) {
            manque |= !Files.exists(dossier.resolve(f));
        }
        if (!manque) {
            return;
        }
        Map<String, String> copies = new LinkedHashMap<>();
        for (String f : FICHIERS) {
            copies.put(f, ressource(plugin, "assets/" + f));
        }
        JeuMojang.ecrire(dossier, copies, ressource(plugin, "assets/" + JeuMojang.FICHIER_VERSION).trim());
    }

    /** Les fichiers en place viennent d'une autre version du jeu que celle du serveur. */
    public static boolean aRefaire(JavaPlugin plugin) {
        return !versionDuServeur().equals(JeuMojang.versionEnPlace(dossier(plugin)));
    }

    /** Télécharge et refait les fichiers pour la version du serveur. Hors du fil du serveur (quelques secondes). */
    public static void refaire(JavaPlugin plugin) throws IOException, InterruptedException {
        String version = versionDuServeur();
        JeuMojang mojang = new JeuMojang(plugin.getName());
        JsonObject description = mojang.version(version);
        byte[] francais = mojang.langue(description, "fr_fr");
        Map<String, String> fichiers = new LinkedHashMap<>();
        fichiers.put("noms.yml", JeuMojang.nomsYaml(francais,
                "# Noms français des objets du jeu (" + version + "), tirés des fichiers du jeu.\n" + NE_PAS_MODIFIER));
        byte[] anglais = JeuMojang.anglaisDuServeur();
        if (anglais != null) {
            fichiers.put("noms-anglais.yml", JeuMojang.nomsYaml(anglais,
                    "# Noms anglais des objets du jeu (" + version + "), tirés des fichiers du jeu.\n" + NE_PAS_MODIFIER));
        }
        JeuMojang.ecrire(dossier(plugin), fichiers, version);
    }

    private static String ressource(JavaPlugin plugin, String chemin) throws IOException {
        try (InputStream in = plugin.getResource(chemin)) {
            if (in == null) {
                throw new IOException(chemin + " absent du jar");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
