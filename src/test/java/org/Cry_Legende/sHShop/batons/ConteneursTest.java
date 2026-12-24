package org.Cry_Legende.sHShop.batons;

import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les coffres ordinaires vus par un bâton de vente, sans serveur : qui les regarde, et ce qui en est retiré. */
class ConteneursTest {

    /** Une pile qui n'a besoin d'aucun registre du jeu. */
    private static final class Pile extends ItemStack {
        @Override
        public boolean isEmpty() {
            return false;
        }
    }

    private static HumanEntity joueur() {
        return (HumanEntity) Proxy.newProxyInstance(ConteneursTest.class.getClassLoader(), new Class<?>[]{HumanEntity.class},
                (moi, m, a) -> null);
    }

    private static Inventory coffre(List<HumanEntity> spectateurs, ItemStack... cases) {
        return (Inventory) Proxy.newProxyInstance(ConteneursTest.class.getClassLoader(), new Class<?>[]{Inventory.class},
                (moi, m, a) -> switch (m.getName()) {
                    case "getViewers" -> spectateurs;
                    case "getContents" -> cases.clone();
                    case "setItem" -> {
                        cases[(int) a[0]] = (ItemStack) a[1];
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    /** Un grand coffre tel que le serveur le rend : assemblé à neuf, sans spectateur à lui. */
    private static Inventory grandCoffre(Inventory gauche, Inventory droite) {
        return (Inventory) Proxy.newProxyInstance(ConteneursTest.class.getClassLoader(), new Class<?>[]{DoubleChestInventory.class},
                (moi, m, a) -> switch (m.getName()) {
                    case "getViewers" -> List.of();
                    case "getLeftSide" -> gauche;
                    case "getRightSide" -> droite;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    @Test
    void unGrandCoffreRegardeEstReconnuParSesMoities() {
        Inventory libre = coffre(List.of());
        Inventory regarde = coffre(List.of(joueur()));
        assertFalse(Conteneurs.regarde(libre));
        assertTrue(Conteneurs.regarde(regarde));
        assertFalse(Conteneurs.regarde(grandCoffre(libre, libre)));
        assertTrue(Conteneurs.regarde(grandCoffre(regarde, regarde)));
        assertTrue(Conteneurs.regarde(grandCoffre(libre, regarde)));
    }

    @Test
    void lesPilesVenduesSortentTellesQuelles() {
        ItemStack vendue = new Pile();
        ItemStack gardee = new Pile();
        ItemStack[] cases = {vendue, null, gardee};
        assertEquals(List.of(vendue), Conteneurs.choisir(coffre(List.of(), cases), p -> p == vendue, false));
        assertArrayEquals(new ItemStack[]{vendue, null, gardee}, cases, "une simple lecture ne retire rien");
        List<ItemStack> piles = Conteneurs.choisir(coffre(List.of(), cases), p -> p == vendue, true);
        assertSame(vendue, piles.getFirst());
        assertEquals(1, piles.size());
        assertArrayEquals(new ItemStack[]{null, null, gardee}, cases);
    }

    @Test
    void uneErreurPendantLeTriNeRetireRien() {
        ItemStack[] cases = {new Pile(), new Pile(), new Pile()};
        ItemStack[] avant = cases.clone();
        List<ItemStack> vues = new ArrayList<>();
        assertThrows(IllegalStateException.class, () -> Conteneurs.choisir(coffre(List.of(), cases), p -> {
            vues.add(p);
            if (vues.size() == 3) {
                throw new IllegalStateException("droit illisible");
            }
            return true;
        }, true));
        assertArrayEquals(avant, cases);
    }
}
