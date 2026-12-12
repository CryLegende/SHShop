package org.Cry_Legende.sHShop.api;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Une vente faite dans la boutique (menus, /vendre, menu de dépôt), après le paiement. Non annulable. */
public final class SHShopVenteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player joueur;
    private final String article;
    private final ItemStack objet;
    private final int quantite;
    private final double montant;
    private final String canal;

    public SHShopVenteEvent(Player joueur, String article, ItemStack objet, int quantite, double montant, String canal) {
        super(!Bukkit.isPrimaryThread());
        this.joueur = joueur;
        this.article = article;
        this.objet = objet;
        this.quantite = quantite;
        this.montant = montant;
        this.canal = canal;
    }

    public Player getJoueur() {
        return joueur;
    }

    /** Clé de l'article : {@code <categorie>:<id>}. */
    public String getArticle() {
        return article;
    }

    /** L'objet (quantité 1, copie). */
    public ItemStack getObjet() {
        return objet.clone();
    }

    public int getQuantite() {
        return quantite;
    }

    /** Le montant versé au joueur (barème compris). */
    public double getMontant() {
        return montant;
    }

    /** menu, vendre, depot ou rachat. */
    public String getCanal() {
        return canal;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
