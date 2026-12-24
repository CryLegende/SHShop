package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.Cry_Legende.sHShop.catalogue.ChargeurCatalogue;
import org.Cry_Legende.sHShop.menus.ConfigMenus;
import org.Cry_Legende.sHShop.menus.ConfigMenusAcces;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.Modificateurs;
import org.Cry_Legende.socle.FusionYaml;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatsTest {

    private static final File RESSOURCES = new File("src/main/resources");

    @TempDir
    Path dossier;

    /** Un dossier categories/ avec ces fichiers (nom, contenu, nom, contenu…). */
    private ChargeurCatalogue.Resultat lire(String... nomEtTexte) throws IOException {
        for (int i = 0; i + 1 < nomEtTexte.length; i += 2) {
            Files.writeString(dossier.resolve(nomEtTexte[i]), nomEtTexte[i + 1]);
        }
        return ChargeurCatalogue.charger(dossier.toFile(), Article.Comparaison.COMPLET, m -> true);
    }

    @Test
    void categorieAuFormatDeLaSpecification() throws IOException {
        String yml = """
                titre: '&8&lShop &8| Blocs (page {page})'
                lignes: 6
                permission: ''
                remplissage: BLACK_STAINED_GLASS_PANE
                boutons:
                  precedent: 39
                  retour: 40
                  suivant: 41
                decors:
                  solde:
                    case: 53
                    objet:
                      materiau: GOLD_INGOT
                      nom: '&6&lVos SHCoins'
                      lore: ['&f{solde} SHCoins']
                articles:
                  stone:
                    objet: STONE
                    page: 1
                    case: 10
                    achat: 150
                    vente: 1
                  creaking_heart:
                    objet: CREAKING_HEART
                    page: 2
                    case: 22
                    vente: 35000
                    comparer: materiau
                    permission: ''
                    marche: false
                  tete:
                    objet:
                      materiau: PLAYER_HEAD
                      nom: '&eTête'
                      texture: 'abc'
                    case: 11
                    achat: 500
                """;
        ChargeurCatalogue.Resultat r = lire("Blocs.yml", yml);
        assertTrue(r.erreurs().isEmpty(), r.erreurs().toString());
        assertTrue(r.avertissements().isEmpty(), r.avertissements().toString());
        Catalogue c = r.catalogue();
        Categorie cat = c.categorie("BLOCS");
        assertNotNull(cat);
        assertEquals(2, cat.pages);
        assertEquals(39, cat.casePrecedent);
        assertEquals(41, cat.caseSuivant);
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, cat.remplissage.materiau);
        assertEquals(1, cat.decors.size());
        assertEquals("&f{solde} SHCoins", cat.decors.getFirst().objet().lore.getFirst());
        Article pierre = c.article("blocs:stone");
        assertEquals(150, pierre.achat);
        assertEquals(1, pierre.vente);
        assertEquals(Article.Comparaison.COMPLET, pierre.comparer);
        assertTrue(pierre.marche);
        Article coeur = c.article("blocs:creaking_heart");
        assertFalse(coeur.achetable());
        assertEquals(Article.Comparaison.MATERIAU, coeur.comparer);
        assertFalse(coeur.marche);
        assertEquals(2, coeur.page);
        assertEquals(22, coeur.caseMenu);
        Article tete = c.article("blocs:tete");
        assertFalse(tete.prototypeNu());
        assertFalse(tete.vendable());
        assertEquals(pierre, c.premierVendable(Material.STONE));
        assertNull(c.premierVendable(Material.PLAYER_HEAD));
        assertEquals(tete, c.premierAchetable(Material.PLAYER_HEAD));
    }

    @Test
    void articlesMalEcritsSontIgnoresAvecUnAvertissement() throws IOException {
        String yml = """
                lignes: 3
                articles:
                  hors:
                    objet: STONE
                    case: 27
                    vente: 1
                  inconnu:
                    objet: PAS_UN_OBJET
                    case: 1
                    vente: 1
                  premier:
                    objet: DIRT
                    case: 2
                    vente: 1
                  doublon:
                    objet: SAND
                    case: 2
                    vente: 1
                  rien:
                    objet: GLASS
                    case: 3
                  zero:
                    objet: KELP
                    case: 4
                    achat: 7000
                    vente: 0
                """;
        ChargeurCatalogue.Resultat r = lire("test.yml", yml);
        assertEquals(4, r.avertissements().size(), r.avertissements().toString());
        Catalogue c = r.catalogue();
        assertNull(c.article("test:hors"));
        assertNull(c.article("test:inconnu"));
        assertNull(c.article("test:doublon"));
        assertNotNull(c.article("test:rien"));
        assertFalse(c.article("test:zero").vendable());
        assertNull(c.premierVendable(Material.KELP));
    }

    @Test
    void erreursSilencieusesSignalees() throws IOException {
        String a = """
                decors:
                  solde:
                    case: 10
                    objet: GOLD_INGOT
                articles:
                  stone:
                    objet: STONE
                    case: 10
                    vente: 1
                  dirt:
                    objet: DIRT
                    case: 11
                    vente: "1,5"
                  sand:
                    objet: SAND
                    case: 12
                    vente: "beaucoup"
                """;
        String b = """
                articles:
                  stone2:
                    objet: STONE
                    case: 0
                    vente: 2
                """;
        ChargeurCatalogue.Resultat r = lire("a.yml", a, "b.yml", b);
        List<String> av = r.avertissements();
        assertTrue(av.stream().anyMatch(x -> x.contains("couvre l'article stone")), av.toString());
        assertTrue(av.stream().anyMatch(x -> x.contains("écrit en texte")), av.toString());
        assertTrue(av.stream().anyMatch(x -> x.contains("illisible")), av.toString());
        assertTrue(av.stream().anyMatch(x -> x.contains("ne se vendra jamais")), av.toString());
        assertEquals(1.5, r.catalogue().article("a:dirt").vente);
        assertFalse(r.catalogue().article("a:sand").vendable());
    }

    @Test
    void fautesDeFrappeDites() throws IOException {
        ChargeurCatalogue.Resultat r = lire("a.yml", """
                titres: '&8Blocs'
                articles:
                  stone:
                    objet:
                      materiau: STONE
                      non: '&eCaillou'
                    case: 0
                    vent: 5
                    achat: 10
                    comparer: materiaux
                """);
        List<String> av = r.avertissements();
        for (String faute : List.of("« titres »", "« non »", "« vent »", "« materiaux »")) {
            assertTrue(av.stream().anyMatch(x -> x.contains(faute)), faute + " : " + av);
        }
        assertEquals(4, av.size(), av.toString());
        assertEquals(Article.Comparaison.COMPLET, r.catalogue().article("a:stone").comparer);
    }

    /** Un bouton que le staff a changé garde ce qu'il a écrit, même s'il porte le nom d'un bouton livré. */
    @Test
    void unBoutonDuServeurNeReprendRienDuJar() throws Exception {
        String jar = Files.readString(new File(RESSOURCES, "menu.yml").toPath());
        String ecrit = """
                principal:
                  boutons:
                    evenement:
                      case: 20
                      objet: NETHER_STAR
                    rachat:
                      case: 36
                      objet:
                        materiau: CLOCK
                      action: rachete
                boutons-communs:
                  retour:
                    case: 49
                    objet:
                      materiau: PAPER
                      brillant: true
                piles:
                  bouton-impossible: BARRIER
                """;
        // comme FichierConfig : options nouvelles ajoutées au fichier, valeurs du jar par défaut ; dans une section de contenu,
        // l'entrée du jar que le serveur écrit aussi n'y est plus
        List<String> contenus = List.of(ConfigMenus.CONTENUS);
        FusionYaml.Resultat complet = FusionYaml.completer(ecrit, jar, contenus);
        assertNull(complet.erreur);
        assertTrue(FusionYaml.verifier(complet.texte, jar, contenus).isEmpty(), "aucune fausse alerte");
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.loadFromString(complet.texte);
        YamlConfiguration livre = YamlConfiguration.loadConfiguration(new File(RESSOURCES, "menu.yml"));
        for (String chemin : livre.getKeys(true)) {
            if (serveur.isSet(chemin) && contenus.stream().anyMatch(c -> chemin.matches(c.replace(".", "\\.").replace("*", "[^.]+") + "\\..+"))) {
                livre.set(chemin, null);
            }
        }
        serveur.setDefaults(livre);
        List<String> avert = new ArrayList<>();
        ConfigMenus m = ConfigMenus.lire(serveur, x -> true, avert::add);
        assertEquals(2, m.principal.boutons().size());
        ConfigMenus.Bouton evenement = m.principal.boutons().getFirst();
        assertEquals(20, evenement.premiere());
        assertFalse(evenement.siEvenement());
        ConfigMenus.Bouton rachat = m.principal.boutons().get(1);
        assertTrue(rachat.commandes().isEmpty());
        assertTrue(rachat.objet().lore.isEmpty());
        assertEquals(1, avert.size(), avert.toString());
        assertTrue(avert.getFirst().contains("« rachete »"));
        assertTrue(m.retour.objet().lore.isEmpty(), "une description retirée par le staff ne revient pas");
        assertEquals(Boolean.TRUE, m.retour.objet().brillant);
        assertEquals(Material.BARRIER, m.piles.impossible().materiau);
        assertEquals("&aAcheter {n} stacks", m.piles.bouton().nom, "un objet absent du fichier prend celui du jar");
        assertEquals(ConfigMenus.BOUTONS_QUANTITE.size(), m.quantite.boutons().size());
    }

    @Test
    void ciblesAbsentesDites() throws Exception {
        Catalogue c = lire("blocs.yml", "articles:\n  stone:\n    objet: STONE\n    case: 0\n    vente: 1\n").catalogue();
        List<String> avert = new ArrayList<>();
        ConfigMenus m = ConfigMenus.lire(YamlConfiguration.loadConfiguration(new File(RESSOURCES, "menu.yml")), x -> true, avert::add);
        YamlConfiguration e = new YamlConfiguration();
        e.loadFromString("evenements:\n  x:\n    cibles:\n      categories:\n        - bloc\n      articles:\n        - blocs:stone\n        - blocs:ston\n");
        Evenements ev = Evenements.lire(e, ZoneId.of("Europe/Paris"), t -> Set.of(), avert::add);
        assertTrue(avert.isEmpty(), avert.toString());
        Fichiers.ciblesInconnues(m, ev, c, avert);
        assertEquals(3, avert.size(), avert.toString());
        assertTrue(avert.get(0).contains("agriculture"), avert.toString());
        assertTrue(avert.get(1).contains("categories/bloc.yml"), avert.toString());
        assertTrue(avert.get(2).contains("blocs:ston"), avert.toString());
    }

    @Test
    void erreurDeYamlNommeLeFichier() throws IOException {
        ChargeurCatalogue.Resultat r = lire("bon.yml", "articles: {}", "casse.yml", "articles:\n  a: [\n");
        assertEquals(1, r.erreurs().size());
        assertTrue(r.erreurs().getFirst().startsWith("categories/casse.yml, ligne 3 : "), r.erreurs().getFirst());
        assertNotNull(r.catalogue().categorie("bon"));
    }

    @Test
    void indexContinuEntreCategories() throws IOException {
        ChargeurCatalogue.Resultat r = lire("a.yml", "articles:\n  x:\n    objet: STONE\n    case: 0\n    vente: 1\n",
                "b.yml", "articles:\n  y:\n    objet: DIRT\n    case: 0\n    vente: 1\n  z:\n    objet: SAND\n    case: 1\n    vente: 1\n");
        List<Article> l = r.catalogue().articles();
        for (int i = 0; i < l.size(); i++) {
            assertEquals(i, l.get(i).index);
        }
        assertEquals(3, l.size());
    }

    @Test
    void categoriesDuJar() {
        ChargeurCatalogue.Resultat r = ChargeurCatalogue.charger(new File(RESSOURCES, "categories"), Article.Comparaison.COMPLET, m -> true);
        assertTrue(r.erreurs().isEmpty(), r.erreurs().toString());
        assertTrue(r.avertissements().isEmpty(), r.avertissements().toString());
        assertEquals(Set.of("agriculture", "blocs"), r.catalogue().categories().keySet());
        assertEquals(2, r.catalogue().categorie("blocs").pages);
    }

    @Test
    void menuDuJar() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(RESSOURCES, "menu.yml"));
        List<String> avert = new ArrayList<>();
        ConfigMenus m = ConfigMenus.lire(y, x -> true, avert::add);
        assertTrue(avert.isEmpty(), avert.toString());
        assertEquals(5, m.principal.lignes());
        assertEquals(8, m.principal.boutons().size());
        assertTrue(m.principal.boutons().stream().anyMatch(ConfigMenus.Bouton::siEvenement));
        assertTrue(m.principal.boutons().stream().anyMatch(ConfigMenus.Bouton::siAucunEvenement));
        assertEquals(49, m.retour.premiere());
        assertEquals(ConfigMenus.BOUTONS_QUANTITE.size(), m.quantite.boutons().size());
        assertEquals(17, m.quantite.bouton("definir-64").premiere());
        assertEquals(34, m.piles.cases().length);
        assertEquals(28, m.piles.cases()[27]);
        assertNull(m.piles.bouton().materiau);
        assertEquals(5, m.depot.colonneValider());
        assertEquals(45, m.recherche.cases().length);
        assertEquals("shop", m.rachat.retour().commande());
        assertEquals(53, m.rachat.suivant().premiere());
        assertEquals(6, m.loreArticle.size());
        ConfigMenus.Bouton evenement = m.principal.boutons().stream().filter(ConfigMenus.Bouton::siEvenement).findFirst().orElseThrow();
        assertEquals("evenement", evenement.id());
        ConfigMenus.Bouton vitres = m.principal.boutons().stream().filter(b -> b.id().equals("vitres-grises")).findFirst().orElseThrow();
        assertEquals(12, vitres.cases().length);
    }

    @Test
    void configEtEvenementsDuJar() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new File(RESSOURCES, "config.yml"));
        List<String> avert = new ArrayList<>();
        Bareme b = Bareme.lire(c.getConfigurationSection("bareme"), avert::add);
        assertFalse(b.actif());
        assertEquals(2, b.tranches().size());
        assertTrue(Modificateurs.lire(c, avert::add).vide());
        assertEquals(List.of("shinventorypages:is_switcher"), c.getStringList("vente.jamais-vendus"));
        assertTrue(c.getBoolean("vente.exclure-armure"));
        assertFalse(c.getBoolean("vente.exclure-main-secondaire"));
        YamlConfiguration e = YamlConfiguration.loadConfiguration(new File(RESSOURCES, "evenements.yml"));
        Evenements ev = Evenements.lire(e, ZoneId.of("Europe/Paris"), t -> Set.of(), avert::add);
        assertTrue(avert.isEmpty(), avert.toString());
        assertEquals(1, ev.liste().size());
        assertTrue(ev.actifs(Map.of(), System.currentTimeMillis()).isEmpty());
    }

    @Test
    void casesEcritesEnPlages() {
        List<String> avert = new ArrayList<>();
        ConfigMenus.Bouton b = null;
        YamlConfiguration y = new YamlConfiguration();
        y.set("x.cases", List.of("0-2", "5", "2", "60", "a-b"));
        y.set("x.objet", "STONE");
        b = ConfigMenusAcces.bouton(y, avert);
        assertEquals(List.of(0, 1, 2, 5), java.util.Arrays.stream(b.cases()).boxed().toList());
        assertEquals(1, avert.size());
    }
}
