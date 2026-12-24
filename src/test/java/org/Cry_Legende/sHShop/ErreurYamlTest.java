package org.Cry_Legende.sHShop;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que le staff lit quand un fichier est faux. */
class ErreurYamlTest {

    @TempDir
    Path dossier;

    @Test
    void laLigneFautiveEstDonnee() {
        String texte = "articles:\n  stone:\n    objet: \"STONE\n";
        InvalidConfigurationException e = assertThrows(InvalidConfigurationException.class,
                () -> new YamlConfiguration().loadFromString(texte));
        assertEquals("categories/blocs.yml, ligne 3 : un guillemet ouvert et jamais refermé",
                ErreurYaml.dire("categories/blocs.yml", texte, e));
    }

    @Test
    void unFichierEnregistreEnAnsiEstExplique() throws IOException {
        Path f = dossier.resolve("blocs.yml");
        Files.write(f, "titre: Évènement".getBytes(StandardCharsets.ISO_8859_1));
        IOException e = assertThrows(IOException.class, () -> Files.readString(f, StandardCharsets.UTF_8));
        assertTrue(ErreurYaml.dire("categories/blocs.yml", null, e).startsWith("categories/blocs.yml : pas enregistré en UTF-8"));
    }

    @Test
    void uneAutreErreurGardeSonMessage() {
        assertEquals("ventes.yml : disque plein", ErreurYaml.dire("ventes.yml", null, new IOException("disque plein")));
    }
}
