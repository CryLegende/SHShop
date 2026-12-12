package org.Cry_Legende.sHShop.api;

import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * API de la boutique. Disponible par le ServicesManager de Bukkit ({@code Bukkit.getServicesManager().load(SHShopAPI.class)})
 * ou par {@link #get()}. Toutes les méthodes sont sûres depuis n'importe quel fil et ne bloquent jamais.
 */
public interface SHShopAPI {

    /** L'API de la boutique en service, ou null si SHShop n'est pas démarré. */
    static @Nullable SHShopAPI get() {
        return Acces.api;
    }

    /**
     * Prix de vente d'UNE unité de cet objet pour ce joueur (modificateurs, évènements, cours ; pas le barème).
     * -1 si l'objet ne se vend pas. Joueur null ou hors ligne = sans modificateur de permission.
     */
    double prixVente(@Nullable OfflinePlayer joueur, ItemStack objet);

    /** Prix d'achat d'une unité, -1 si l'objet ne s'achète pas. */
    double prixAchat(@Nullable OfflinePlayer joueur, ItemStack objet);

    /**
     * Une vente faite et payée par un autre plugin (bâton de vente, coffres) : applique le barème du joueur, compte la vente
     * (totaux par jour, marché, total du jour) et renvoie le montant que l'appelant doit verser (= montantBrut quand le
     * barème est coupé). canal : « baton », « coffre »…
     */
    double declarerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, String canal);
}
