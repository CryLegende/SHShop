package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.Cry_Legende.socle.Voile;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Un menu de la boutique ouvert par un joueur. Tous les clics y sont annulés avant d'arriver ici : le menu ne fait que
 * réagir au clic (aucun objet ne bouge jamais entre le menu et l'inventaire), sauf le menu de dépôt qui a ses propres règles.
 */
public abstract class MenuShop implements InventoryHolder {

    protected final SHShop plugin;
    protected final Player joueur;
    protected Inventory inventaire;

    protected MenuShop(SHShop plugin, Player joueur) {
        this.plugin = plugin;
        this.joueur = joueur;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventaire;
    }

    /** Crée l'inventaire (placeholders du titre remplacés pour le joueur) et le remplit. */
    protected void creer(int lignes, String titre) {
        creerBrut(lignes, texte(titre));
    }

    /** Crée l'inventaire avec un titre déjà prêt (rien n'y est remplacé) et le remplit. */
    protected void creerBrut(int lignes, String titrePret) {
        inventaire = Bukkit.createInventory(this, Math.clamp(lignes, 1, 6) * 9, Textes.LEGACY.deserialize(titrePret));
        remplir();
    }

    /** Pose le contenu du menu. */
    protected abstract void remplir();

    /** Un clic dans le haut du menu (déjà annulé). */
    public abstract void clic(int slot, ClickType type);

    /** Ouvre le menu au joueur. */
    public void ouvrir() {
        Voile.montrer(joueur);
        joueur.openInventory(inventaire);
    }

    /** Le texte préparé pour ce joueur : placeholders de la boutique et de PlaceholderAPI. */
    protected String texte(String t) {
        return plugin.placeholders().appliquer(joueur, t);
    }

    /** L'objet d'une description, ses textes préparés pour ce joueur. */
    protected ItemStack objet(DescriptionObjet d, Material defaut, List<Component> loreEnPlus, int quantite) {
        return voiler(d, d.construire(this::texte, defaut, loreEnPlus, quantite, plugin.getLogger()));
    }

    /** L'objet, voilé si sa description le demande. */
    protected ItemStack voiler(DescriptionObjet d, ItemStack objet) {
        return d.voile ? Voile.poser(joueur, objet, d.sansVoile) : objet;
    }

    /** Pose le remplissage dans toutes les cases vides. */
    protected void remplissage(DescriptionObjet d) {
        if (d == null) {
            return;
        }
        ItemStack r = objet(d, null, null, 0);
        for (int i = 0; i < inventaire.getSize(); i++) {
            ItemStack o = inventaire.getItem(i);
            if (o == null || o.isEmpty()) {
                inventaire.setItem(i, r);
            }
        }
    }

    /** Cet article dans le catalogue en place (null s'il a disparu au rechargement). */
    protected Article actuel(Article a) {
        return a == null ? null : plugin.prix().etat().catalogue.article(a.cle);
    }

    protected void poser(ConfigMenus.Bouton b, ItemStack objet) {
        if (b == null) {
            return;
        }
        for (int c : b.cases()) {
            if (c >= 0 && c < inventaire.getSize()) {
                inventaire.setItem(c, objet);
            }
        }
    }

    protected boolean sur(ConfigMenus.Bouton b, int slot) {
        if (b == null) {
            return false;
        }
        for (int c : b.cases()) {
            if (c == slot) {
                return true;
            }
        }
        return false;
    }
}
