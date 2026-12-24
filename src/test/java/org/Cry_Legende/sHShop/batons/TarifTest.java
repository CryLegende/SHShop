package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHShop.boutique.Bonus;
import org.Cry_Legende.sHShop.boutique.Ventes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.ChargeurCatalogue;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le prix annoncé au premier clic d'un bâton est celui de la vente qui suit. */
class TarifTest {

    /** Une pile qui n'a besoin d'aucun registre du jeu : un matériau et un nombre. */
    private static final class Pile extends ItemStack {
        private final Material materiau;
        private final int nombre;

        Pile(Material materiau, int nombre) {
            this.materiau = materiau;
            this.nombre = nombre;
        }

        @Override
        public Material getType() {
            return materiau;
        }

        @Override
        public int getAmount() {
            return nombre;
        }

        @Override
        public boolean isEmpty() {
            return nombre <= 0;
        }

        @Override
        public boolean hasItemMeta() {
            return false;
        }

        @Override
        public boolean isSimilar(ItemStack autre) {
            return autre != null && autre.getType() == materiau;
        }

        @Override
        public ItemStack asOne() {
            return new Pile(materiau, 1);
        }
    }

    @TempDir
    Path dossier;

    private Tarif tarif() throws IOException {
        Files.writeString(dossier.resolve("blocs.yml"),
                "articles:\n  dirt:\n    objet: DIRT\n    case: 0\n    vente: 2\n  sand:\n    objet: SAND\n    case: 1\n    vente: 0.5\n");
        EtatPrix etat = EtatPrix.construire(ChargeurCatalogue.charger(dossier.toFile(), Article.Comparaison.COMPLET, m -> true).catalogue(),
                List.of(), Map.of(), false, false, false, Set.of(), Set.of());
        UUID id = UUID.randomUUID();
        Player joueur = (Player) Proxy.newProxyInstance(TarifTest.class.getClassLoader(), new Class<?>[]{Player.class},
                (moi, m, a) -> m.getName().equals("getUniqueId") ? id : false);
        return new Tarif(joueur, new MoteurPrix(etat), new Ventes(null), x -> false);
    }

    private static double annonce(Tarif t, double multiplicateur) {
        return t.estimationAjustee(new Bonus(null), Batons.CANAL, multiplicateur);
    }

    /** Une réserve de shop essaie un seul exemplaire, puis rend toutes ses piles. */
    @Test
    void unConteneurQuiEssaieUnExemplaireEstCompteEnEntier() throws IOException {
        Tarif t = tarif();
        assertTrue(t.vendable(new Pile(Material.DIRT, 1)));
        t.estimer(List.of(new Pile(Material.DIRT, 64), new Pile(Material.DIRT, 64), new Pile(Material.DIRT, 10)));
        assertEquals(276, annonce(t, 1.0), 1e-9);
        assertEquals(358.8, annonce(t, 1.3), 1e-9);
    }

    @Test
    void leMontantAnnonceEstCeluiDeLaVente() throws IOException {
        Pile terre = new Pile(Material.DIRT, 64);
        Pile sable = new Pile(Material.SAND, 7);
        Tarif avant = tarif();
        assertTrue(avant.vendable(terre) && avant.vendable(sable));
        assertFalse(avant.vendable(new Pile(Material.STONE, 64)));
        avant.estimer(List.of(terre, sable, new Pile(Material.STONE, 64)));
        Tarif vente = tarif();
        double vendu = vente.compter(terre) + vente.compter(sable) + vente.compter(new Pile(Material.STONE, 64));
        assertEquals(131.5, vendu, 1e-9);
        assertEquals(vendu, annonce(avant, 1.0), 1e-9);
    }
}
