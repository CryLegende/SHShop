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
        InvalidConfigurationException e = assertThrows(InvalidConfigurationException.class,
                () -> new YamlConfiguration().loadFromString("vente:\n  fait: bon\n  rien: \"sans fin\n"));
        // comme le socle la rend : l'erreur de lecture est la cause d'une erreur qui nomme le fichier
        String resume = ErreurYaml.resume(new InvalidConfigurationException("messages.yml : " + e.getMessage(), e));
        assertTrue(resume.matches("ligne [34] : .+"), resume);
        assertEquals(-1, resume.indexOf('\n'));
    }

    @Test
    void unFichierEnregistreEnAnsiEstExplique() throws IOException {
        Path f = dossier.resolve("menu.yml");
        Files.write(f, "titre: Évènement".getBytes(StandardCharsets.ISO_8859_1));
        IOException e = assertThrows(IOException.class, () -> Files.readString(f, StandardCharsets.UTF_8));
        assertTrue(ErreurYaml.resume(e).contains("UTF-8"));
    }

    @Test
    void uneAutreErreurGardeSaPremiereLigne() {
        assertEquals("disque plein", ErreurYaml.resume(new IOException("disque plein\ndétail")));
    }
}
