package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.Dons;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.IntConsumer;

/**
 * Ce dont la boutique a besoin de SHInventoryPages. Cette interface ne nomme aucune de ses classes : sans lui,
 * {@link LienPages} n'est jamais chargée et seul l'inventaire porté compte.
 */
public interface Pages {

    Pages AUCUNE = new Pages() {
        @Override
        public int appliquerAuxPages(Player joueur, String operation, IntConsumer action) {
            return 0;
        }

        @Override
        public int placeLibre(Player joueur, ItemStack objet) {
            return -1;
        }

        @Override
        public void donner(Player joueur, ItemStack... objets) {
            Dons.donner(joueur, objets);
        }

        @Override
        public boolean pagesOuvertes(Player joueur) {
            return true;
        }
    };

    /** Applique {@code action} à chaque autre page du joueur posée comme inventaire porté ; nombre de pages traitées. */
    int appliquerAuxPages(Player joueur, String operation, IntConsumer action);

    /** Place pour {@code objet} dans l'inventaire porté et les autres pages, ou -1 sans SHInventoryPages. */
    int placeLibre(Player joueur, ItemStack objet);

    /** Donne en utilisant l'inventaire porté puis les autres pages ; un reste est posé sur le joueur ({@link Dons}). */
    void donner(Player joueur, ItemStack... objets);

    /** Faux quand l'inventaire porté appartient à un autre plugin (parcours, arène, monde interdit). */
    boolean pagesOuvertes(Player joueur);
}
