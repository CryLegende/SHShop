package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.donnees.LotsRachat;
import org.Cry_Legende.sHShop.donnees.Rachats;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RachatTest {

    private static final long HEURE = 3_600_000L;
    private static final long MINUTE = 60_000L;

    @Test
    void uneVenteRecenteNeRepoussePasLExpirationDesAnciennes() {
        LotsRachat l = new LotsRachat();
        l.ajouter(64, 64, 0, HEURE, MINUTE);
        // vendu toutes les 20 s pendant deux heures : chaque lot garde sa propre expiration
        for (long t = 20_000; t < 2 * HEURE; t += 20_000) {
            l.ajouter(64, 64, t, HEURE, MINUTE);
        }
        long maintenant = 2 * HEURE;
        l.purger(maintenant);
        long q = l.quantite(maintenant);
        // seule la dernière heure reste rachetable (lots d'une minute au plus)
        assertTrue(q <= 64L * (HEURE / 20_000 + 3), "quantité " + q);
        assertTrue(q >= 64L * (HEURE / 20_000 - 3), "quantité " + q);
        assertTrue(l.expire(maintenant) <= maintenant + HEURE);
    }

    @Test
    void laFusionGardeLExpirationDuPremierLot() {
        LotsRachat l = new LotsRachat();
        l.ajouter(10, 10, 0, HEURE, MINUTE);
        l.ajouter(10, 10, 30_000, HEURE, MINUTE);
        assertEquals(1, l.lots().size());
        assertEquals(HEURE, l.lots().getFirst().expire);
        assertEquals(0, l.quantite(HEURE));
        l.ajouter(5, 5, 90_000, HEURE, MINUTE);
        assertEquals(2, l.lots().size());
    }

    @Test
    void lesPlusAnciensLotsPartentDAbordAuPrixTouche() {
        LotsRachat l = new LotsRachat();
        l.ajouter(64, 32, 0, HEURE, MINUTE);
        l.ajouter(64, 64, 2 * MINUTE, HEURE, MINUTE);
        assertEquals(32 + 32, l.recuPour(96, MINUTE * 3), 1e-9);
        List<LotsRachat.Lot> pris = l.prendre(96, MINUTE * 3);
        assertEquals(2, pris.size());
        assertEquals(64, pris.get(0).quantite);
        assertEquals(32, pris.get(1).quantite);
        assertEquals(32, l.quantite(MINUTE * 3));
        assertEquals(32, l.prix(MINUTE * 3), 1e-9);
        l.remettre(pris);
        assertEquals(128, l.quantite(MINUTE * 3));
        assertEquals(96, l.prix(MINUTE * 3), 1e-9);
        assertEquals(HEURE, l.lots().getFirst().expire);
    }

    @Test
    void unLotExpireNeSeRachetePlus() {
        LotsRachat l = new LotsRachat();
        l.ajouter(64, 32, 0, HEURE, MINUTE);
        assertTrue(l.prendre(64, HEURE).isEmpty());
        assertEquals(0, l.quantite(HEURE));
    }

    @Test
    void racheterApresUnEvenementCouteLePrixDuMoment() {
        // vendu 64 blés à 2 (128), puis +20 % : racheter coûte 153,60, revendre rapporte 153,60
        assertEquals(153.6, Rachats.cout(128, 153.6), 1e-9);
        // le prix a baissé : le rachat coûte ce que la vente a rapporté
        assertEquals(128, Rachats.cout(128, 100), 1e-9);
        // l'objet ne se vend plus
        assertEquals(128, Rachats.cout(128, 0), 1e-9);
    }
}
