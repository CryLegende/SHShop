package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHInventoryPages.api.ISHInventoryPagesAPI;
import org.Cry_Legende.sHShop.Dons;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.IntConsumer;

/**
 * Pont vers SHInventoryPages, chargé seulement s'il est installé. L'API est relue à chaque appel : SHInventoryPages
 * remplace son instance quand il est rechargé.
 */
public final class LienPages implements Pages {

    private LienPages() {
    }

    /** Point d'entrée : la classe n'est résolue qu'à cet appel, donc jamais sans SHInventoryPages. */
    public static Pages ouvrir() {
        if (api() == null) {
            throw new IllegalStateException("API de SHInventoryPages absente du ServicesManager");
        }
        return new LienPages();
    }

    private static ISHInventoryPagesAPI api() {
        return Bukkit.getServicesManager().load(ISHInventoryPagesAPI.class);
    }

    @Override
    public int appliquerAuxPages(Player joueur, String operation, IntConsumer action) {
        ISHInventoryPagesAPI api = api();
        if (api == null || !api.isLoaded(joueur)) {
            return 0;
        }
        return api.applyToStoredPages(joueur, operation, action);
    }

    @Override
    public int placeLibre(Player joueur, ItemStack objet) {
        ISHInventoryPagesAPI api = api();
        return api == null || !api.isLoaded(joueur) ? -1 : api.getFreeSpace(joueur, objet);
    }

    @Override
    public boolean pagesOuvertes(Player joueur) {
        ISHInventoryPagesAPI api = api();
        return api == null || !api.isLoaded(joueur) || api.arePagesOpen(joueur);
    }

    @Override
    public void donner(Player joueur, ItemStack... objets) {
        ISHInventoryPagesAPI api = api();
        if (api == null || !api.isLoaded(joueur)) {
            Dons.donner(joueur, objets);
            return;
        }
        api.addItems(joueur, objets).values().forEach(reste -> Dons.poser(joueur, reste));
    }
}
