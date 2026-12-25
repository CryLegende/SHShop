package org.Cry_Legende.sHShop.api;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Un clic de bâton de vente qui aboutit : le prix vient d'être montré, ou le contenu du conteneur vient d'être payé. Pour les plugins qui montrent
 * le geste ; il ne s'annule pas. Appelé pendant le clic, sur le fil du joueur, avant que l'objet ne s'use.
 */
public final class SHShopBatonEvent extends PlayerEvent {

    public enum Moment { PRIX, VENTE }

    private static final HandlerList ECOUTEURS = new HandlerList();

    private final Moment moment;
    private final EquipmentSlot main;
    private final String baton;
    private final double multiplicateur;
    private final int restantes;
    private boolean casseMontree;

    public SHShopBatonEvent(Player joueur, Moment moment, EquipmentSlot main, String baton, double multiplicateur, int restantes) {
        super(joueur, !Bukkit.isPrimaryThread());
        this.moment = moment;
        this.main = main;
        this.baton = baton;
        this.multiplicateur = multiplicateur;
        this.restantes = restantes;
    }

    public Moment moment() {
        return moment;
    }

    /** La main qui tient le bâton. */
    public EquipmentSlot main() {
        return main;
    }

    /** L'id du bâton dans batons.yml. */
    public String baton() {
        return baton;
    }

    public double multiplicateur() {
        return multiplicateur;
    }

    /** Les utilisations qui lui restent après ce clic ; 0 : c'était la dernière, l'objet disparaît. */
    public int restantes() {
        return restantes;
    }

    /** Un plugin montre lui-même le bâton qui casse : le jeu ne joue pas son éclat d'objet cassé. */
    public void montrerLaCasse() {
        casseMontree = true;
    }

    public boolean casseMontree() {
        return casseMontree;
    }

    /** Personne n'écoute : inutile de le construire. */
    public static boolean ecoute() {
        return ECOUTEURS.getRegisteredListeners().length > 0;
    }

    @Override
    public HandlerList getHandlers() {
        return ECOUTEURS;
    }

    public static HandlerList getHandlerList() {
        return ECOUTEURS;
    }
}
