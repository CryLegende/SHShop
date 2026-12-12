package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Correspondance;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class CorrespondanceTest {

    private static Article nu(String id, Material m, Article.Comparaison c, String permission) {
        return new Article("cat", id, 0, DescriptionObjet.simple(m), 1, 0, 10, 5, c, permission, true, "");
    }

    private static Article decrit(String id, Material m) {
        DescriptionObjet d = new DescriptionObjet(m, 1, "&6Spécial", List.of(), Map.of(), null, null, null, null, false);
        return new Article("cat", id, 0, d, 1, 0, 10, 5, Article.Comparaison.COMPLET, "", true, "");
    }

    @Test
    void objetNuSeVendObjetRenommeNon() {
        Article pierre = nu("stone", Material.STONE, Article.Comparaison.COMPLET, "");
        Article[] c = {pierre};
        assertSame(pierre, Correspondance.choisir(c, () -> false, a -> false, null));
        assertNull(Correspondance.choisir(c, () -> true, a -> false, null));
    }

    @Test
    void comparaisonParMateriauAccepteTout() {
        Article coeur = nu("creaking_heart", Material.CREAKING_HEART, Article.Comparaison.MATERIAU, "");
        assertSame(coeur, Correspondance.choisir(new Article[]{coeur}, () -> true, a -> false, null));
    }

    @Test
    void lePlusPrecisDAbord() {
        Article special = decrit("special", Material.PAPER);
        Article simple = nu("paper", Material.PAPER, Article.Comparaison.COMPLET, "");
        Article large = nu("tout", Material.PAPER, Article.Comparaison.MATERIAU, "");
        Article[] c = {special, simple, large};
        assertSame(special, Correspondance.choisir(c, () -> true, a -> a == special, null));
        assertSame(simple, Correspondance.choisir(c, () -> false, a -> false, null));
        assertSame(large, Correspondance.choisir(c, () -> true, a -> false, null));
    }

    @Test
    void lesDonneesNeSontLuesQuUneFois() {
        Article a1 = nu("a", Material.STONE, Article.Comparaison.COMPLET, "x");
        Article a2 = nu("b", Material.STONE, Article.Comparaison.COMPLET, "");
        AtomicInteger lectures = new AtomicInteger();
        Correspondance.choisir(new Article[]{a1, a2}, () -> {
            lectures.incrementAndGet();
            return true;
        }, a -> false, null);
        assertEquals(1, lectures.get());
    }

    @Test
    void permissionDeLArticleEtDeLaCategorie() {
        Article vip = nu("vip", Material.DIAMOND, Article.Comparaison.COMPLET, "shop.vip");
        Article[] c = {vip};
        assertNull(Correspondance.choisir(c, () -> false, a -> false, PrixTest.joueur()));
        assertSame(vip, Correspondance.choisir(c, () -> false, a -> false, PrixTest.joueur("shop.vip")));
        assertSame(vip, Correspondance.choisir(c, () -> false, a -> false, null));
        Article fermee = new Article("vip", "or", 0, DescriptionObjet.simple(Material.GOLD_INGOT), 1, 0, 10, 5,
                Article.Comparaison.COMPLET, "", true, "shop.categorie");
        assertNull(Correspondance.choisir(new Article[]{fermee}, () -> false, a -> false, PrixTest.joueur("shop.vip")));
    }
}
