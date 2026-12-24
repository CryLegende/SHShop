package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.Cry_Legende.sHShop.donnees.TotauxJour;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.Marche;
import org.Cry_Legende.sHShop.prix.Modificateurs;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permissible;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrixTest {

    static final double EPS = 1e-9;

    static Article article(String cat, String id, int index, Material m, double achat, double vente) {
        return new Article(cat, id, index, DescriptionObjet.simple(m), 1, index, achat, vente, Article.Comparaison.COMPLET, "", true, "");
    }

    static Catalogue catalogue(Article... a) {
        Map<String, List<Article>> parCat = new HashMap<>();
        for (Article x : a) {
            parCat.computeIfAbsent(x.categorie, k -> new ArrayList<>()).add(x);
        }
        List<Categorie> cats = new ArrayList<>();
        parCat.forEach((id, l) -> cats.add(new Categorie(id, id, 6, "", null, -1, -1, -1, List.of(), l)));
        return new Catalogue(cats);
    }

    /** Un joueur qui a seulement ces permissions. */
    static Permissible joueur(String... permissions) {
        Set<String> p = Set.of(permissions);
        return (Permissible) Proxy.newProxyInstance(Permissible.class.getClassLoader(), new Class<?>[]{Permissible.class},
                (o, m, args) -> m.getName().equals("hasPermission") ? p.contains(String.valueOf(args[0])) : null);
    }

    @Test
    void prixDeBaseSansRien() {
        Article pierre = article("blocs", "stone", 0, Material.STONE, 150, 1);
        Catalogue c = catalogue(pierre);
        EtatPrix e = EtatPrix.construire(c, List.of(), Map.of(), true, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        assertEquals(1, m.vente(e, pierre, mods), EPS);
        assertEquals(150, m.achat(e, pierre, mods), EPS);
    }

    @Test
    void articleSansVenteOuAchat() {
        Article oeuf = article("divers", "egg", 0, Material.EGG, -1, 0);
        Catalogue c = catalogue(oeuf);
        EtatPrix e = EtatPrix.construire(c, List.of(), Map.of(), true, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        assertEquals(-1, m.vente(e, oeuf, m.modificateurs(null)), EPS);
        assertEquals(-1, m.achat(e, oeuf, m.modificateurs(null)), EPS);
        assertFalse(oeuf.vendable());
    }

    @Test
    void modificateursLeMeilleurDeChaqueSens() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("modificateurs", List.of(Map.of("permission", "a", "achat", -5, "vente", 5),
                Map.of("permission", "b", "achat", -10, "vente", 2)));
        Modificateurs mods = Modificateurs.lire(y, s -> {
        });
        double[] deux = mods.pour(joueur("a", "b"));
        assertEquals(0.90, deux[0], EPS);
        assertEquals(1.05, deux[1], EPS);
        double[] aucun = mods.pour(joueur());
        assertEquals(1.0, aucun[0], EPS);
        assertEquals(1.0, aucun[1], EPS);
        assertEquals(1.0, mods.pour(null)[1], EPS);
    }

    @Test
    void evenementsSeMultiplientEtCiblent() {
        Article ble = article("agriculture", "wheat", 0, Material.WHEAT, 20, 2);
        Article pierre = article("blocs", "stone", 1, Material.STONE, 150, 1);
        Catalogue c = catalogue(ble, pierre);
        Evenements.EvenementPrix cat = new Evenements.EvenementPrix("a", "A", Set.of("agriculture"), Set.of(), Set.of(), 1.0, 1.2,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        Evenements.EvenementPrix mat = new Evenements.EvenementPrix("b", "B", Set.of(), Set.of(), Set.of(Material.WHEAT), 0.9, 1.5,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e = EtatPrix.construire(c, List.of(cat, mat), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        m.regler(Modificateurs.AUCUN, false);
        double[] mods = m.modificateurs(null);
        assertEquals(2 * 1.2 * 1.5, m.vente(e, ble, mods), EPS);
        assertEquals(20 * 0.9, m.achat(e, ble, mods), EPS);
        assertEquals(1, m.vente(e, pierre, mods), EPS);
        assertEquals("a", e.evenement(ble).id());
        assertNull(e.evenement(pierre));
    }

    @Test
    void venteJamaisAuDessusDeLAchat() {
        Article ble = article("agriculture", "wheat", 0, Material.WHEAT, 20, 15);
        Catalogue c = catalogue(ble);
        Evenements.EvenementPrix fou = new Evenements.EvenementPrix("x", "X", Set.of("agriculture"), Set.of(), Set.of(), 1.0, 3.0,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e = EtatPrix.construire(c, List.of(fou), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        assertEquals(20, m.vente(e, ble, m.modificateurs(null)), EPS);
        m.regler(Modificateurs.AUCUN, false);
        assertEquals(45, m.vente(e, ble, m.modificateurs(null)), EPS);
    }

    @Test
    void prixSansEvenementPourLeBonusEtLePrixBarre() {
        Article ble = article("agriculture", "wheat", 0, Material.WHEAT, 20, 2);
        Catalogue c = catalogue(ble);
        Evenements.EvenementPrix recoltes = new Evenements.EvenementPrix("r", "R", Set.of("agriculture"), Set.of(), Set.of(), 1.0, 1.4,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e = EtatPrix.construire(c, List.of(recoltes), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        assertEquals(2.8, m.vente(e, ble, mods, true), EPS);
        assertEquals(2, m.vente(e, ble, mods, false), EPS);
        assertEquals(m.vente(e, ble, mods), m.vente(e, ble, mods, true), EPS);
    }

    @Test
    void achatMoinsCherNeFaitJamaisVendrePlusCherQuOnAchete() {
        // bâtisseurs : -15 % à l'achat ; un bloc acheté 10 et vendu 9 s'achète 8,50 : il se vend alors 8,50 au plus
        Article brique = article("blocs", "bricks", 0, Material.BRICKS, 10, 9);
        Catalogue c = catalogue(brique);
        Evenements.EvenementPrix batisseurs = new Evenements.EvenementPrix("b", "B", Set.of("blocs"), Set.of(), Set.of(), 0.85, 1.0,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e = EtatPrix.construire(c, List.of(batisseurs), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        assertEquals(8.5, m.achat(e, brique, mods), EPS);
        assertTrue(m.vente(e, brique, mods) <= m.achat(e, brique, mods) + EPS);
        // vente +40 % sur un objet acheté 2,50 et vendu 2 : 2,80 ramené à 2,50
        Article ble = article("agriculture", "wheat", 0, Material.WHEAT, 2.5, 2);
        Catalogue c2 = catalogue(ble);
        Evenements.EvenementPrix recoltes = new Evenements.EvenementPrix("r", "R", Set.of("agriculture"), Set.of(), Set.of(), 1.0, 1.4,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e2 = EtatPrix.construire(c2, List.of(recoltes), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m2 = new MoteurPrix(e2);
        assertEquals(2.5, m2.vente(e2, ble, m2.modificateurs(null)), EPS);
    }

    @Test
    void prixRameneAZeroNeSeVendNiNeSAchete() {
        Article ble = article("agriculture", "wheat", 0, Material.WHEAT, 20, 2);
        Catalogue c = catalogue(ble);
        Evenements.EvenementPrix gratuit = new Evenements.EvenementPrix("g", "G", Set.of("agriculture"), Set.of(), Set.of(), 0.0, 1.0,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e = EtatPrix.construire(c, List.of(gratuit), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        assertEquals(-1, m.achat(e, ble, mods), EPS);
        assertEquals(2, m.vente(e, ble, mods), EPS);
        m.regler(Modificateurs.AUCUN, true, true);
        assertEquals(0, m.achat(e, ble, mods), EPS);
        assertEquals(-1, m.vente(e, ble, mods), EPS);
        Evenements.EvenementPrix rien = new Evenements.EvenementPrix("r", "R", Set.of("agriculture"), Set.of(), Set.of(), 1.0, 0.0,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        EtatPrix e2 = EtatPrix.construire(c, List.of(rien), Map.of(), false, false, true, Set.of(), Set.of());
        assertEquals(-1, m.vente(e2, ble, mods), EPS);
    }

    @Test
    void datesEtForcagesDesEvenements() {
        Evenements.EvenementPrix date = new Evenements.EvenementPrix("noel", "Noël", Set.of(), Set.of(), Set.of(), 1, 1.1, 1000, 2000, true);
        Evenements.EvenementPrix main = new Evenements.EvenementPrix("main", "Main", Set.of(), Set.of(), Set.of(), 1, 1.1,
                Long.MIN_VALUE, Long.MAX_VALUE, false);
        Evenements ev = new Evenements(List.of(date, main));
        Map<String, Evenements.Forcage> aucun = Map.of();
        assertFalse(Evenements.actif(date, aucun, 999));
        assertTrue(Evenements.actif(date, aucun, 1000));
        assertFalse(Evenements.actif(date, aucun, 2000));
        assertFalse(Evenements.actif(main, aucun, 1500));
        assertTrue(Evenements.actif(main, Map.of("main", new Evenements.Forcage(true, 0)), 1500));
        assertTrue(Evenements.actif(main, Map.of("main", new Evenements.Forcage(true, 1600)), 1500));
        assertFalse(Evenements.actif(main, Map.of("main", new Evenements.Forcage(true, 1600)), 1700));
        assertFalse(Evenements.actif(date, Map.of("noel", new Evenements.Forcage(false, 2000)), 1500));
        assertEquals(1000, ev.prochainChangement(aucun, 500));
        assertEquals(2000, ev.prochainChangement(aucun, 1500));
        assertEquals(1, ev.nettoyer(Map.of("main", new Evenements.Forcage(true, 0), "perdu", new Evenements.Forcage(true, 0)), 0).size());
        assertEquals("+20 %", Evenements.EvenementPrix.pourcent(1.2));
        assertEquals("-10 %", Evenements.EvenementPrix.pourcent(0.9));
    }

    @Test
    void evenementsLusDansLeFichier() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("evenements.week-end.nom", "&dWeek-end");
        y.set("evenements.week-end.cibles.categories", List.of("Agriculture"));
        y.set("evenements.week-end.cibles.materiaux", List.of("WHEAT", "PAS_UN_OBJET"));
        y.set("evenements.week-end.cibles.tags", List.of("#minecraft:logs"));
        y.set("evenements.week-end.vente", 20);
        y.set("evenements.week-end.achat", -10);
        y.set("evenements.week-end.debut", "2026-12-24 18:00");
        y.set("evenements.week-end.fin", "mauvaise date");
        List<String> avert = new ArrayList<>();
        Evenements ev = Evenements.lire(y, ZoneId.of("Europe/Paris"), t -> Set.of(Material.OAK_LOG), avert::add);
        Evenements.EvenementPrix e = ev.evenement("WEEK-END");
        assertEquals(1.2, e.vente(), EPS);
        assertEquals(0.9, e.achat(), EPS);
        assertTrue(e.categories().contains("agriculture"));
        assertTrue(e.materiaux().containsAll(Set.of(Material.WHEAT, Material.OAK_LOG)));
        // sa fin est illisible : il ne commence pas tout seul, il ne s'arrêterait plus
        assertFalse(e.date());
        assertEquals(2, avert.size());
    }

    @Test
    void coursDuMarcheSuitLaLargeurDesVentes() {
        Marche.Reglage r = new Marche.Reglage(0.10, 1.0, 0.5, 2, 7, 30);
        assertEquals(1.0, Marche.cible(5, 5, r), EPS);
        assertEquals(0.9, Marche.cible(10, 5, r), EPS);
        assertEquals(1.05, Marche.cible(2.5, 5, r), EPS);
        assertEquals(1.1, Marche.cible(0, 5, r), EPS);
        assertEquals(1.0, Marche.cible(10, 1, r), EPS);
        // un pas sur deux vers la cible, puis bornage
        assertEquals(0.95, Marche.lisser(1.0, 0.9, r), EPS);
        assertEquals(0.9, Marche.lisser(0.85, 0.8, r), EPS);
        assertEquals(1.0, Marche.lisser(Double.NaN, 1.0, r), EPS);
        Map<Long, Integer> parJour = new HashMap<>();
        for (long j = 70; j < 100; j++) {
            parJour.put(j, j >= 93 ? 10 : 4);
        }
        parJour.put(100L, 999);
        assertEquals(10, Marche.moyenne(parJour, 100, 7), EPS);
        assertEquals((23 * 4 + 7 * 10) / 30.0, Marche.moyenne(parJour, 100, 30), EPS);
        assertEquals(6, Marche.pourcent(1.06));
    }

    @Test
    void coursAppliqueALaVenteSeulement() {
        Article pierre = article("blocs", "stone", 0, Material.STONE, 150, 10);
        Catalogue c = catalogue(pierre);
        EtatPrix e = EtatPrix.construire(c, List.of(), Map.of("blocs:stone", 0.92), true, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        assertEquals(9.2, m.vente(e, pierre, mods), EPS);
        assertEquals(150, m.achat(e, pierre, mods), EPS);
        EtatPrix exclu = EtatPrix.construire(c, List.of(), Map.of("blocs:stone", 0.92), true, false, true, Set.of("blocs"), Set.of());
        assertEquals(10, m.vente(exclu, pierre, mods), EPS);
        assertEquals(1.0, exclu.indice(pierre), EPS);
    }

    @Test
    void articleDUnAncienCatalogueRetrouveSaPlace() {
        Article ancien = article("blocs", "stone", 5, Material.STONE, 150, 1);
        Article nouveau = article("blocs", "stone", 0, Material.STONE, 150, 3);
        EtatPrix e = EtatPrix.construire(catalogue(nouveau), List.of(), Map.of(), false, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        assertEquals(3, m.vente(e, ancien, m.modificateurs(null)), EPS);
        Article disparu = article("blocs", "dirt", 0, Material.DIRT, 1, 1);
        assertEquals(-1, m.vente(e, disparu, m.modificateurs(null)), EPS);
    }

    @Test
    void totalArrondiAuCentime() {
        assertEquals(1.4, MoteurPrix.total(0.2, 7), EPS);
        assertEquals(37.04, MoteurPrix.total(0.1234567, 300), EPS);
        assertEquals(0, MoteurPrix.total(0, 64), EPS);
    }

    @Test
    void baremeParTranches() {
        Bareme b = new Bareme(true, List.of(new Bareme.Tranche(1000, 0.85), new Bareme.Tranche(5000, 0.70)));
        assertEquals(500, b.net(0, 500), EPS);
        assertEquals(1000 + 500 * 0.85, b.net(0, 1500), EPS);
        assertEquals(1000 * 0.85, b.net(2000, 1000), EPS);
        assertEquals(1000 * 0.85 + 1000 * 0.70, b.net(4000, 2000), EPS);
        assertEquals(1000 + 4000 * 0.85 + 1000 * 0.70, b.net(0, 6000), EPS);
        assertNull(b.tranche(999));
        assertEquals(0.85, b.tranche(1000).taux(), EPS);
        assertEquals(0.70, b.tranche(9000).taux(), EPS);
        assertEquals(5000, b.suivante(1200).aPartirDe(), EPS);
        Bareme coupe = new Bareme(false, List.of(new Bareme.Tranche(1000, 0.5)));
        assertEquals(6000, coupe.net(0, 6000), EPS);
        assertFalse(coupe.actif());
    }

    @Test
    void baremeLuDansLaConfig() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("bareme.actif", true);
        y.set("bareme.tranches", List.of(Map.of("a-partir-de", 5000, "taux", 70), Map.of("a-partir-de", 1000, "taux", 85),
                Map.of("a-partir-de", -1, "taux", 50)));
        List<String> avert = new ArrayList<>();
        Bareme b = Bareme.lire(y.getConfigurationSection("bareme"), avert::add);
        assertTrue(b.actif());
        assertEquals(2, b.tranches().size());
        assertEquals(1000, b.tranches().getFirst().aPartirDe(), EPS);
        assertEquals(1, avert.size());
    }

    @Test
    void totauxDuJourEtBareme() {
        TotauxJour t = new TotauxJour(ZoneId.of("Europe/Paris"));
        Bareme b = new Bareme(true, List.of(new Bareme.Tranche(1000, 0.5)));
        UUID j = UUID.randomUUID();
        TotauxJour.Application a1 = t.appliquer(j, 800, b);
        assertEquals(800, a1.net(), EPS);
        assertEquals(0, a1.avant(), EPS);
        TotauxJour.Application a2 = t.appliquer(j, 400, b);
        assertEquals(200 + 100, a2.net(), EPS);
        assertEquals(800, a2.avant(), EPS);
        assertEquals(1200, t.brut(j), EPS);
        assertEquals(1100, t.net(j), EPS);
        t.annuler(j, 400, 300);
        assertEquals(800, t.brut(j), EPS);
        t.reprendre(Map.of(j, new double[]{100, 100}), t.aujourdhui());
        assertEquals(900, t.brut(j), EPS);
        t.reprendre(Map.of(j, new double[]{100, 100}), t.aujourdhui() - 1);
        assertEquals(900, t.brut(j), EPS);
    }

    /** Coût du calcul d'un prix (moteur seul, sans objet ni serveur) : affiché, pas vérifié. */
    @Test
    void coutDuMoteur() {
        List<Article> l = new ArrayList<>();
        Material[] mats = {Material.STONE, Material.DIRT, Material.WHEAT, Material.CARROT, Material.SAND};
        for (int i = 0; i < mats.length; i++) {
            l.add(article("c", "a" + i, i, mats[i], 100, 5));
        }
        Catalogue c = catalogue(l.toArray(Article[]::new));
        EtatPrix e = EtatPrix.construire(c, List.of(), Map.of("c:a0", 0.95), true, false, true, Set.of(), Set.of());
        MoteurPrix m = new MoteurPrix(e);
        double[] mods = m.modificateurs(null);
        double s = 0;
        for (int i = 0; i < 2_000_000; i++) {
            s += m.vente(e, l.get(i % 5), mods);
        }
        long t0 = System.nanoTime();
        int n = 10_000_000;
        for (int i = 0; i < n; i++) {
            s += m.vente(e, l.get(i % 5), mods);
        }
        long ns = System.nanoTime() - t0;
        System.out.printf("Moteur de prix : %.1f ns par prix de vente (%s)%n", ns / (double) n, s > 0 ? "ok" : "?");
        assertTrue(s > 0);
    }
}
