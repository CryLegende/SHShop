package org.Cry_Legende.sHShop.menus;

import org.Cry_Legende.sHShop.noms.RechercheFloue;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RechercheTest {

    /** 16 000 caractères de mots d'une lettre : le pire cas d'une recherche (une variante par paire de mots voisins). */
    private static String enorme() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; b.length() < 16_000; i++) {
            b.append(i % 10).append(' ');
        }
        return b.substring(0, 16_000);
    }

    @Test
    void leTexteEstCoupeAvantToutCalcul() {
        String t = Saisies.couperRecherche(enorme());
        assertTrue(t.length() <= 48, t);
        assertTrue(t.split(" ").length <= 8, t);
        assertEquals("pomme dorée", Saisies.couperRecherche("  pomme dorée  "));
        assertEquals("a b c d e f g h", Saisies.couperRecherche("a b c d e f g h i j k"));
    }

    @Test
    void uneRechercheEnormeResteRapide() throws Exception {
        Map<String, Object> yaml;
        try (Reader r = Files.newBufferedReader(Path.of("src/main/resources/assets/noms.yml"), StandardCharsets.UTF_8)) {
            yaml = new Yaml().load(r);
        }
        @SuppressWarnings("unchecked")
        Map<String, String> objets = (Map<String, String>) yaml.get("objets");
        RechercheFloue moteur = new RechercheFloue(4, 8, 2, 3, List.of("de", "la", "le", "d"), Map.of());
        List<RechercheFloue.Document> docs = new ArrayList<>();
        for (Map.Entry<String, String> e : objets.entrySet()) {
            if (docs.size() == 320) {
                break;
            }
            docs.add(moteur.document(e.getValue(), List.of(e.getKey()), List.of()));
        }
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            positions.add(i);
        }
        moteur.classer("roche", positions, docs::get, 45);
        long t0 = System.nanoTime();
        moteur.classer(enorme(), positions, docs::get, 45);
        long brut = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime();
        moteur.classer(Saisies.couperRecherche(enorme()), positions, docs::get, 45);
        long coupe = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("Recherche de 16 000 caractères : " + brut + " ms (moteur seul), " + coupe + " ms (texte coupé)");
        assertTrue(brut < 500, brut + " ms");
        assertTrue(coupe < 500, coupe + " ms");
    }
}
