package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.prix.Evenements;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Évènements qui reviennent (repetition) et commandes de début et de fin lues dans evenements.yml. */
class EvenementsTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private static long ms(String date) {
        return LocalDateTime.parse(date, Evenements.FORMAT).atZone(PARIS).toInstant().toEpochMilli();
    }

    private static Evenements lire(String yaml, List<String> avertissements) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return Evenements.lire(y, PARIS, t -> Set.of(), avertissements::add);
    }

    @Test
    void periodeQuiRevientTousLesQuatreSamedis() throws Exception {
        List<String> av = new ArrayList<>();
        Evenements ev = lire("""
                evenements:
                  recoltes:
                    nom: Récoltes
                    cibles: {categories: [agriculture]}
                    vente: 25
                    debut: '2026-12-19 00:00'
                    fin: '2026-12-21 00:00'
                    repetition: 28
                    commandes-debut: ['/sbc {nom} {vente} jusqu''au {fin}', '  ']
                    commandes-fin: []
                """, av);
        assertTrue(av.isEmpty(), av.toString());
        Evenements.EvenementPrix e = ev.evenement("recoltes");
        assertEquals(List.of("sbc {nom} {vente} jusqu'au {fin}"), e.commandesDebut());
        Map<String, Evenements.Forcage> aucun = Map.of();
        assertFalse(Evenements.actif(e, aucun, ms("2026-12-18 23:59")));
        assertTrue(Evenements.actif(e, aucun, ms("2026-12-19 00:00")));
        assertTrue(Evenements.actif(e, aucun, ms("2026-12-20 23:59")));
        assertFalse(Evenements.actif(e, aucun, ms("2026-12-21 00:00")));
        assertFalse(Evenements.actif(e, aucun, ms("2027-01-15 12:00")));
        assertTrue(Evenements.actif(e, aucun, ms("2027-01-16 08:00")));
        // passage à l'heure d'été (28/03/2027) : la période suivante commence toujours à minuit, heure de Paris
        assertTrue(Evenements.actif(e, aucun, ms("2027-04-10 00:00")));
        assertFalse(Evenements.actif(e, aucun, ms("2027-04-09 23:59")));
        assertEquals(ms("2027-01-16 00:00"), ev.prochainChangement(aucun, ms("2026-12-22 10:00")));
        assertEquals(ms("2026-12-21 00:00"), ev.prochainChangement(aucun, ms("2026-12-19 10:00")));
        assertEquals(ms("2026-12-21 00:00"), Evenements.finEnCours(e, ms("2026-12-20 10:00")));
        assertEquals(0, Evenements.finEnCours(e, ms("2026-12-22 10:00")));
        assertEquals(ms("2027-01-16 00:00"), Evenements.fenetre(e, ms("2026-12-22 10:00"))[0]);
        // arrêté pour sa période en cours : la suivante a lieu
        Map<String, Evenements.Forcage> arrete = Map.of("recoltes", new Evenements.Forcage(false, ms("2026-12-21 00:00")));
        assertFalse(Evenements.actif(e, arrete, ms("2026-12-20 10:00")));
        assertTrue(Evenements.actif(e, arrete, ms("2027-01-16 10:00")));
    }

    @Test
    void repetitionSansFinOuTropCourteIgnoree() throws Exception {
        List<String> av = new ArrayList<>();
        Evenements ev = lire("""
                evenements:
                  sans-fin:
                    debut: '2026-12-19 00:00'
                    repetition: 7
                  trop-long:
                    debut: '2026-12-19 00:00'
                    fin: '2026-12-29 00:00'
                    repetition: 7
                  main:
                    vente: 10
                """, av);
        assertEquals(2, av.size(), av.toString());
        assertEquals(0, ev.evenement("sans-fin").repetition());
        assertEquals(0, ev.evenement("trop-long").repetition());
        assertFalse(Evenements.actif(ev.evenement("trop-long"), Map.of(), ms("2026-12-29 00:00")));
        assertNull(Evenements.fenetre(ev.evenement("main"), ms("2026-12-19 00:00")));
        assertTrue(ev.evenement("main").commandesDebut().isEmpty());
    }

    @Test
    void plafondCanauxSansBonusEtTextes() throws Exception {
        List<String> av = new ArrayList<>();
        Evenements ev = lire("""
                evenements:
                  recoltes:
                    nom: Week-end des récoltes
                    cibles: {categories: [agriculture]}
                    vente: 40
                    description: 'Les objets de la catégorie Agriculture'
                    resume: 'vos récoltes se vendent {vente} plus cher'
                    plafond: 50000
                    sans-bonus: [Coffre]
                  batisseurs:
                    nom: Bâtisseurs
                    cibles: {categories: [blocs]}
                    achat: -15
                    plafond: -3
                """, av);
        Evenements.EvenementPrix r = ev.evenement("recoltes");
        assertEquals(50_000, r.plafond(), 1e-9);
        assertTrue(r.plafonne());
        assertTrue(r.sansBonus("coffre"));
        assertFalse(r.sansBonus("baton"));
        assertEquals("vos récoltes se vendent 40 % plus cher", r.texte(r.resume()));
        Evenements.EvenementPrix b = ev.evenement("batisseurs");
        assertFalse(b.plafonne());
        assertEquals("15 %", Evenements.EvenementPrix.pourcentSansSigne(b.achat()));
        assertEquals(1, av.size(), av.toString());
    }

    @Test
    void unPlafondMalEcritNeDisparaitPasEnSilence() throws Exception {
        List<String> av = new ArrayList<>();
        Evenements ev = lire("""
                evenements:
                  guillemets:
                    vente: "40"
                    plafond: "50 000"
                  faute:
                    vente: 40
                    plafon: 50000
                """, av);
        Evenements.EvenementPrix g = ev.evenement("guillemets");
        assertEquals(50_000, g.plafond(), 1e-9);
        assertEquals(1.4, g.vente(), 1e-9);
        assertEquals(3, av.size(), av.toString());
        assertTrue(av.stream().anyMatch(x -> x.contains("faute") && x.contains("« plafon »")), av.toString());
    }

    @Test
    void uneDateIllisibleNeLancePasUnEvenementSansFin() throws Exception {
        List<String> av = new ArrayList<>();
        Evenements ev = lire("""
                evenements:
                  noel:
                    vente: 40
                    debut: '2026-12-24 18:00'
                    fin: '26/12/2026'
                  a-l-envers:
                    debut: '2026-12-24 18:00'
                    fin: '2026-12-23 18:00'
                """, av);
        assertEquals(2, av.size(), av.toString());
        assertFalse(Evenements.actif(ev.evenement("noel"), Map.of(), ms("2026-12-25 12:00")));
        assertFalse(Evenements.actif(ev.evenement("noel"), Map.of(), ms("2027-06-01 12:00")));
        assertTrue(Evenements.actif(ev.evenement("noel"), Map.of("noel", new Evenements.Forcage(true, 0)), ms("2026-12-25 12:00")));
        assertFalse(Evenements.actif(ev.evenement("a-l-envers"), Map.of(), ms("2026-12-24 19:00")));
    }
}
