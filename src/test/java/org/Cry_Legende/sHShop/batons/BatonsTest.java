package org.Cry_Legende.sHShop.batons;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatonsTest {

    private static final Logger LOG = Logger.getLogger("test");

    private static ConfigBatons lire(String yaml, List<String> avert) throws Exception {
        YamlConfiguration c = new YamlConfiguration();
        c.loadFromString(yaml);
        return ConfigBatons.lire(c, LOG, avert::add, m -> m != Material.AIR, m -> true, BatonsTest::famille);
    }

    private static Set<Material> famille(String nom) {
        return switch (nom) {
            case "#minecraft:copper_chests" -> Set.of(Material.COPPER_CHEST, Material.WAXED_COPPER_CHEST);
            case "#minecraft:shulker_boxes" -> Set.of(Material.SHULKER_BOX, Material.RED_SHULKER_BOX);
            default -> Set.of();
        };
    }

    @Test
    void uneFamilleDeBlocsVautTousSesBlocs() throws Exception {
        List<String> avert = new ArrayList<>();
        ConfigBatons c = lire("conteneurs:\n  - BARREL\n  - '#minecraft:copper_chests'\n  - '#minecraft:rien'\n", avert);
        assertEquals(Set.of(Material.BARREL, Material.COPPER_CHEST, Material.WAXED_COPPER_CHEST), c.conteneurs);
        assertEquals(1, avert.size(), avert.toString());
        assertTrue(avert.getFirst().contains("#minecraft:rien"), avert.getFirst());
    }

    @Test
    void fichierDuJar() {
        List<String> avert = new ArrayList<>();
        ConfigBatons c = ConfigBatons.lire(YamlConfiguration.loadConfiguration(new File("src/main/resources/batons.yml")), LOG, avert::add,
                m -> m != Material.AIR, m -> true, BatonsTest::famille);
        assertTrue(avert.isEmpty(), avert.toString());
        assertEquals(2, c.tous().size());
        assertTrue(c.confirmation);
        assertEquals(10_000, c.confirmationMs);
        assertTrue(c.conteneurs.contains(Material.CHEST) && c.conteneurs.contains(Material.RED_SHULKER_BOX)
                && c.conteneurs.contains(Material.COPPER_CHEST));
        assertTrue(c.materiaux.contains(Material.GOLDEN_HOE));
        assertEquals(1.3, c.baton("baton_or").multiplicateur());
    }

    @Test
    void idsEnMinusculesEtBatonsMalEcrits() throws Exception {
        List<String> avert = new ArrayList<>();
        ConfigBatons c = lire("""
                batons:
                  SS_legendaire_1:
                    multiplicateur: 1.1
                    utilisations: 750
                    nom: '&dSellStick'
                    description:
                      - '&7• &fDurabilité: &d{utilisations}&7/&d750'
                  sans_utilisations:
                    multiplicateur: 1.3
                  mauvais_materiau:
                    utilisations: 5
                    materiau: PAS_UN_OBJET
                anciens-materiaux:
                  - BLAZE_ROD
                """, avert);
        Baton b = c.baton("ss_legendaire_1");
        assertNotNull(b);
        assertEquals(b, c.baton("SS_Legendaire_1"));
        assertEquals("ss_legendaire_1", b.id());
        assertEquals(750, b.utilisations());
        assertEquals(Material.GOLDEN_HOE, b.materiau());
        assertTrue(b.brillant());
        assertNull(c.baton("sans_utilisations"));
        assertNull(c.baton("mauvais_materiau"));
        assertEquals(2, avert.size(), avert.toString());
        assertTrue(c.materiaux.contains(Material.BLAZE_ROD));
        assertEquals("&7• &fDurabilité: &d42&7/&d750", b.remplir(b.description().getFirst(), 42, 750, "1,10"));
    }

    @Test
    void deuxBatonsDuMemeMultiplicateurAdditionnentLeursUtilisations() throws Exception {
        Baton box = new Baton("sellstick_box1", Material.GOLDEN_HOE, "&dSellStick", List.of("{utilisations}/{maximum}"), true, "", 1, 50);
        Baton gros = new Baton("sellstick_box5", Material.GOLDEN_HOE, "&dSellStick", List.of(), true, "", 1.0, 1000);
        Baton autre = new Baton("sellstick_box2", Material.GOLDEN_HOE, "&dSellStick", List.of(), true, "", 1.1, 25);
        assertTrue(ObjetsBatons.memeMultiplicateur(box, gros));
        assertFalse(ObjetsBatons.memeMultiplicateur(box, autre));
        List<ObjetsBatons.Lu> lus = List.of(new ObjetsBatons.Lu(box, 14, 50, false), new ObjetsBatons.Lu(gros, 1000, 1000, false), new ObjetsBatons.Lu(box, 3, 50, true));
        assertEquals(1017, ObjetsBatons.total(lus, i -> 1));
        assertEquals(1020, ObjetsBatons.total(lus, i -> i == 2 ? 2 : 1), "deux bâtons empilés comptent deux fois");
        assertEquals(-1, ObjetsBatons.total(lus, i -> 1_000_000), "trop pour un seul bâton : rien ne se réunit");
        assertEquals("1017/1017", box.remplir(box.description().getFirst(), 1017, 1017, "1"));
        assertTrue(lire("", new ArrayList<>()).reunion, "actif quand le fichier n'en dit rien");
        assertFalse(lire("reunir:\n  actif: false\n", new ArrayList<>()).reunion);
    }

    @Test
    void empreinteStableEtSensibleAuxTextes() {
        Baton a = new Baton("x", Material.GOLDEN_HOE, "&dSellStick", List.of("&7a", "&7b"), true, "", 1.1, 50);
        Baton memeApparence = new Baton("x", Material.GOLDEN_HOE, "&dSellStick", List.of("&7a", "&7b"), true, "", 1.3, 75);
        Baton autreNom = new Baton("x", Material.GOLDEN_HOE, "&dSellStick ", List.of("&7a", "&7b"), true, "", 1.1, 50);
        Baton sansEclat = new Baton("x", Material.GOLDEN_HOE, "&dSellStick", List.of("&7a", "&7b"), false, "", 1.1, 50);
        assertEquals(a.apparence(), memeApparence.apparence(), "multiplicateur et utilisations ne changent pas l'objet");
        assertNotEquals(a.apparence(), autreNom.apparence());
        assertNotEquals(a.apparence(), sansEclat.apparence());
        assertEquals(a.apparence(), new Baton("x", Material.GOLDEN_HOE, "&dSellStick", List.of("&7a", "&7b"), true, null, 1.1, 50).apparence());
    }

    @Test
    void ancienFormatLuALaRacineDesDonnees() {
        String composants = "[minecraft:custom_data={\"tool-type\":\"sellstick_box2\",\"tool-uses\":24},"
                + "minecraft:custom_name={extra:[{color:\"light_purple\",text:\"SellStick tool-type:faux \"}],text:\"\"}]";
        assertEquals("sellstick_box2", Snbt.cleDesDonnees(composants, ObjetsBatons.ANCIEN_ID));
        assertEquals("24", Snbt.cleDesDonnees(composants, ObjetsBatons.ANCIENNES_UTILISATIONS));
        String sansGuillemets = "[minecraft:custom_data={tool-type:\"ss_legendaire_1\",tool-uses:750}]";
        assertEquals("ss_legendaire_1", Snbt.cleDesDonnees(sansGuillemets, ObjetsBatons.ANCIEN_ID));
        String marqueDansUnPlugin = "[minecraft:custom_data={PublicBukkitValues:{\"autre:tool-type\":\"x\"}}]";
        assertNull(Snbt.cleDesDonnees(marqueDansUnPlugin, ObjetsBatons.ANCIEN_ID), "seule la racine compte");
        assertNull(Snbt.cleDesDonnees("[minecraft:damage=3]", ObjetsBatons.ANCIEN_ID));
    }
}
