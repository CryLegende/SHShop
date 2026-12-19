package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.donnees.Primes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Bonus des évènements de prix par joueur et par période : plafond, annulation, fin de période, fichier. */
class PrimesTest {

    private static final double EPS = 1e-9;
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @TempDir
    File dossier;

    private Primes primes() {
        return new Primes(dossier, Logger.getLogger("test"));
    }

    @Test
    void plafondParJoueurEtParPeriode() {
        Primes p = primes();
        assertEquals(30_000, p.reserver("recoltes@1", A, 30_000, 50_000), EPS);
        // la vente qui franchit le plafond n'en prend que le reste
        assertEquals(20_000, p.reserver("recoltes@1", A, 25_000, 50_000), EPS);
        assertEquals(0, p.reserver("recoltes@1", A, 100, 50_000), EPS);
        assertEquals(0, p.reste("recoltes@1", A, 50_000), EPS);
        // un autre joueur, une autre période : chacun son plafond
        assertEquals(25_000, p.reserver("recoltes@1", B, 25_000, 50_000), EPS);
        assertEquals(100, p.reserver("recoltes@2", A, 100, 50_000), EPS);
        // sans plafond : tout est accordé
        assertEquals(1e9, p.reserver("libre@1", A, 1e9, 0), EPS);
    }

    @Test
    void annulationRendLePlafond() {
        Primes p = primes();
        p.reserver("x@1", A, 50_000, 50_000);
        p.rendre("x@1", A, 12_345.67);
        assertEquals(12_345.67, p.reste("x@1", A, 50_000), 0.001);
        p.rendre("x@1", A, 1e9);
        assertEquals(0, p.bonus("x@1", A), EPS);
    }

    @Test
    void deuxVentesEnMemeTempsNeDepassentPasLePlafond() throws Exception {
        Primes p = primes();
        ExecutorService ex = Executors.newFixedThreadPool(8);
        List<Future<Double>> f = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            f.add(ex.submit(() -> p.reserver("x@1", A, 77.77, 50_000)));
        }
        double total = 0;
        for (Future<Double> x : f) {
            total += x.get();
        }
        ex.shutdown();
        assertEquals(50_000, total, 0.01);
        assertEquals(50_000, p.bonus("x@1", A), 0.01);
    }

    @Test
    void periodesFiniesOublieesEtFichierRelu() {
        Primes p = primes();
        p.reserver("recoltes@1", A, 10, 50_000);
        p.reserver("mineurs@9", B, 20, 50_000);
        p.garder(List.of("mineurs@9"));
        assertEquals(0, p.bonus("recoltes@1", A), EPS);
        p.sauvegarder();
        Primes relu = primes();
        relu.charger();
        assertEquals(20, relu.bonus("mineurs@9", B), EPS);
        assertEquals(0, relu.bonus("recoltes@1", A), EPS);
    }
}
