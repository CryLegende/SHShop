package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.sHShop.prix.Evenements;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les fichiers de donnees/ : rien ne s'y perd. */
class DonneesTest {

    private static final Logger LOG = Logger.getLogger("test");

    @TempDir
    Path dossier;

    @Test
    void unFichierIllisibleEstGardeDeCote() throws IOException {
        String abime = "joueurs:\n  a: 12\n b: [\n";
        Files.writeString(dossier.resolve("ventes.yml"), abime);
        CompteurVentes c = new CompteurVentes(dossier.toFile(), LOG);
        c.charger();
        UUID joueur = UUID.randomUUID();
        c.ajouter(joueur, 3);
        assertTrue(c.sauvegarder());
        File[] cote = dossier.toFile().listFiles((d, n) -> n.startsWith("ventes.yml.illisible-"));
        assertNotNull(cote);
        assertEquals(1, cote.length);
        assertEquals(abime, Files.readString(cote[0].toPath()), "ce que le fichier contenait est toujours là");
        CompteurVentes relu = new CompteurVentes(dossier.toFile(), LOG);
        relu.charger();
        assertEquals(3, relu.ventes(joueur));
    }

    @Test
    void uneVenteDeclareeSAnnuleUneFois() {
        Declarees d = new Declarees();
        Declarees.Vente a = new Declarees.Vente(100, 40, "recoltes@1", 1_000);
        Declarees.Vente b = new Declarees.Vente(60, 0, null, 2_000);
        d.noter("x", a);
        d.noter("x", b);
        assertEquals(b, d.reprendre("x", 3_000), "la plus récente d'abord");
        assertEquals(a, d.reprendre("x", 3_000));
        assertNull(d.reprendre("x", 3_000));
        assertEquals(0, d.nombre());
    }

    @Test
    void lesVentesDeclareesSOublientApresDixMinutes() {
        Declarees d = new Declarees();
        d.noter("vieille", new Declarees.Vente(1, 0, null, 0));
        d.noter("melangee", new Declarees.Vente(1, 0, null, 0));
        d.noter("melangee", new Declarees.Vente(2, 0, null, 500_000));
        assertNull(d.reprendre("vieille", 600_001));
        d.noter("vieille", new Declarees.Vente(1, 0, null, 0));
        d.oublier(600_001);
        assertEquals(1, d.nombre());
        assertEquals(2, d.reprendre("melangee", 600_001).brut());
        assertNull(d.reprendre("melangee", 600_001));
    }

    @Test
    void leMenageNEffacePasUnLancementFaitEnMemeTemps() {
        Forcages f = new Forcages(dossier.toFile(), LOG);
        f.definir("fini", new Evenements.Forcage(true, 1));
        assertFalse(f.garder(m -> m), "rien à retirer");
        assertTrue(f.garder(m -> {
            // le staff lance un évènement pendant le ménage : il attend son tour
            Thread t = new Thread(() -> f.definir("staff", new Evenements.Forcage(true, 0)));
            t.start();
            try {
                t.join(100);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Map.of();
        }));
        for (int i = 0; i < 100 && !f.etat().containsKey("staff"); i++) {
            Thread.onSpinWait();
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        assertEquals(Map.of("staff", new Evenements.Forcage(true, 0)), f.etat());
    }
}
