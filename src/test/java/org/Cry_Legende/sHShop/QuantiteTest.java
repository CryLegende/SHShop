package org.Cry_Legende.sHShop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuantiteTest {

    @Test
    void quantitesEcritesParLesJoueurs() {
        assertEquals(500, Montants.quantite("500", 2304));
        assertEquals(1000, Montants.quantite("1k", 2304));
        assertEquals(2500, Montants.quantite("2,5k", 5000));
        assertEquals(2500, Montants.quantite("2.5K", 5000));
        assertEquals(1000, Montants.quantite("1 000", 2304));
        assertEquals(1000, Montants.quantite(" 1000 ", 2304));
        assertEquals(64, Montants.quantite("64", 64));
    }

    @Test
    void quantitesRefusees() {
        assertEquals(-1, Montants.quantite("", 100));
        assertEquals(-1, Montants.quantite("abc", 100));
        assertEquals(-1, Montants.quantite("0", 100));
        assertEquals(-1, Montants.quantite("-5", 100));
        assertEquals(-1, Montants.quantite("1,5", 100));
        assertEquals(-1, Montants.quantite("101", 100));
        assertEquals(-1, Montants.quantite("3k", 2304));
        assertEquals(-1, Montants.quantite("6e6", 10_000_000));
        assertEquals(-1, Montants.quantite(null, 100));
    }

    @Test
    void montantsAffichesAuFormatFrancais() {
        assertEquals("2 500,50", Montants.nombre(2500.5));
        assertEquals("1 500", Montants.nombre(1500));
        assertEquals("0,20", Montants.nombre(0.2));
        assertEquals("12 345 678", Montants.nombre(12_345_678));
    }

    @Test
    void texteDuJoueurNettoye() {
        assertEquals("pierre shparseother_Cry_Legende_player_ip 4cpage",
                Textes.nettoyer("pierre %shparseother_[Cry_Legende]_[player_ip]% &4§c{page}"));
        assertEquals("", Textes.nettoyer(null));
    }

    @Test
    void dureesDesEvenements() {
        assertEquals(30 * 60_000L, Commandes.duree("30m"));
        assertEquals(2 * 3_600_000L, Commandes.duree("2h"));
        assertEquals(86_400_000L, Commandes.duree("1j"));
        assertEquals(86_400_000L, Commandes.duree("1d"));
        assertEquals(45_000L, Commandes.duree("45s"));
        assertEquals(36_500 * 86_400_000L, Commandes.duree("36500j"));
        assertEquals(0, Commandes.duree("36501j"), "démesurée");
        assertEquals(0, Commandes.duree("99999999999999999j"), "ne déborde pas");
        assertEquals(90 * 60_000L, Commandes.duree("90"));
        assertEquals(0, Commandes.duree("bientôt"));
        assertEquals(0, Commandes.duree("-3h"));
    }
}
