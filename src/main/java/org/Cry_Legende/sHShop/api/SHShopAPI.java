package org.Cry_Legende.sHShop.api;

import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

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
     * -1 si l'objet ne se vend pas. Joueur null ou hors ligne = sans modificateur de permission, et sans contrôle des
     * permissions d'article ou de catégorie (le coffre d'un propriétaire absent vend aussi un article réservé).
     */
    double prixVente(@Nullable OfflinePlayer joueur, ItemStack objet);

    /** Prix d'achat d'une unité, -1 si l'objet ne s'achète pas (joueur null ou hors ligne : comme {@link #prixVente}). */
    double prixAchat(@Nullable OfflinePlayer joueur, ItemStack objet);

    /**
     * Une vente faite et payée par un autre plugin (bâton de vente, coffres) : applique le barème du joueur, compte la vente
     * (totaux par jour, marché, total du jour) et renvoie le montant que l'appelant doit verser (= montantBrut quand le
     * barème est coupé). canal : « baton », « coffre »…
     */
    double declarerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, String canal);

    /**
     * Annule une vente déclarée que l'appelant n'a finalement pas pu payer : elle est retirée du total du jour du joueur, des
     * totaux par jour (marché, statistiques) et du classement. {@code montantVerse} = ce que {@link #declarerVente} a rendu.
     * Sûr depuis tout fil, ne bloque jamais.
     */
    void annulerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, double montantVerse, String canal);

    /**
     * Cet objet est un bâton de vente de la boutique, dans son format actuel ou un format plus ancien encore en
     * circulation : un clic droit avec lui sur un conteneur le vend. Sûr depuis tout fil.
     */
    boolean estUnBaton(@Nullable ItemStack objet);

    /** Un bâton de vente lu dans un objet : son id, son multiplicateur, ce qui lui reste d'utilisations et ce qu'il en avait au plus haut. */
    record BatonLu(String id, double multiplicateur, int utilisations, int maximum) {
    }

    /**
     * Le bâton de vente que porte cet objet, null si ce n'en est pas un ou s'il est d'un format plus ancien (il devient le bâton actuel dès
     * qu'il sert). Assez court pour être demandé à chaque instant. Sûr depuis tout fil.
     */
    @Nullable BatonLu lireBaton(@Nullable ItemStack objet);

    /** Les objets du jeu dont sont faits les bâtons de vente : tout autre objet n'en est pas un. Change au rechargement de la boutique. */
    Set<Material> materiauxDesBatons();
}
