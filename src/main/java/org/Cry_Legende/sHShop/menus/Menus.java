package org.Cry_Legende.sHShop.menus;

import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryView;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les menus de la boutique : ouverture (toujours sur le fil du joueur, au tick suivant quand on vient d'un clic) et
 * aiguillage des clics. Dans un menu de la boutique, tout clic est annulé avant tout autre plugin ; seul le menu de dépôt
 * refait lui-même les gestes sur les vrais objets.
 */
public final class Menus implements Listener {

    private final SHShop plugin;
    private final Map<UUID, Long> derniereAction = new ConcurrentHashMap<>();
    private final java.util.Set<UUID> rachats = ConcurrentHashMap.newKeySet();

    public Menus(SHShop plugin) {
        this.plugin = plugin;
    }

    /** Ouvre au tick suivant, sur le fil du joueur (un menu ne s'ouvre pas pendant un clic). */
    void plusTard(Player p, Runnable r) {
        p.getScheduler().run(plugin, t -> {
            if (p.isOnline()) {
                r.run();
            }
        }, null);
    }

    public void ouvrirPrincipal(Player p) {
        new MenuPrincipal(plugin, this, p).ouvrir();
        plugin.reglages().sonMenuPrincipal.jouer(p);
    }

    /** Ouvre une catégorie après contrôle de ses droits ; faux (message envoyé) sinon. */
    public boolean ouvrirCategorie(Player p, Categorie c, int page, boolean son) {
        if (!c.autorise(p)) {
            plugin.textes().envoyer(p, "boutique.acces-refuse", "shop", c.id);
            plugin.reglages().sonRefus.jouer(p);
            return false;
        }
        if (page < 1 || page > c.pages) {
            plugin.textes().envoyer(p, "boutique.page-inconnue", "shop", c.id, "page", String.valueOf(page));
            return false;
        }
        new MenuArticles(plugin, this, p, c, null, null, page).ouvrir();
        if (son) {
            plugin.reglages().sonCategorie.jouer(p);
        }
        return true;
    }

    public void ouvrirRecherche(Player p, String texte, List<Article> resultats, int page) {
        new MenuArticles(plugin, this, p, null, texte, resultats, page).ouvrir();
    }

    void ouvrirListe(Player p, String texte, List<Article> articles, int page, String titre) {
        new MenuArticles(plugin, this, p, null, texte, articles, page, titre).ouvrir();
    }

    /** Les objets d'un évènement de prix actif (bouton du menu principal) ; s'il vient de finir : le menu principal. */
    public void ouvrirEvenement(Player p, String id) {
        Evenements.EvenementPrix e = null;
        for (Evenements.EvenementPrix x : plugin.prix().etat().actifs) {
            if (x.id().equals(id)) {
                e = x;
            }
        }
        List<Article> articles = e == null ? List.of() : plugin.jetons().articles(e, p);
        if (articles.isEmpty()) {
            plugin.textes().envoyer(p, "boutique.evenement-fini");
            plugin.reglages().sonRefus.jouer(p);
            ouvrirPrincipal(p);
            return;
        }
        ouvrirListe(p, e.nom(), articles, 1, plugin.textes().texte("boutique.evenement-titre"));
        plugin.reglages().sonCategorie.jouer(p);
    }

    public void ouvrirQuantite(Player p, Article a, boolean achat, int quantite, Runnable retour) {
        new MenuQuantite(plugin, this, p, a, achat, quantite, retour).ouvrir();
    }

    public void ouvrirPiles(Player p, Article a, Runnable retour) {
        new MenuPiles(plugin, this, p, a, retour).ouvrir();
    }

    public void ouvrirDepot(Player p) {
        new MenuDepot(plugin, this, p).ouvrir();
    }

    public void ouvrirRachat(Player p, UUID proprietaire, String nom, boolean consultation, int page) {
        MenuRachat m = MenuRachat.creer(plugin, this, p, proprietaire, nom, consultation, page);
        if (m != null) {
            m.ouvrir();
        }
    }

    /** Délai minimal entre deux actions d'un joueur (double clic) : vrai si l'action peut se faire. */
    boolean peutAgir(Player p) {
        long maintenant = System.currentTimeMillis();
        Long avant = derniereAction.get(p.getUniqueId());
        if (avant != null && maintenant - avant < plugin.reglages().intervalleClicMs) {
            return false;
        }
        derniereAction.put(p.getUniqueId(), maintenant);
        return true;
    }

    private static MenuShop menu(InventoryView v) {
        return v.getTopInventory().getHolder(false) instanceof MenuShop m ? m : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void clic(InventoryClickEvent e) {
        MenuShop m = menu(e.getView());
        if (m == null || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        if (m instanceof MenuDepot d) {
            d.clic(e);
            return;
        }
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= e.getView().getTopInventory().getSize() || m.joueur != p || !peutAgir(p)) {
            return;
        }
        m.clic(slot, e.getClick());
    }

    /**
     * Un clic dans un menu de la boutique reste annulé, quoi qu'en disent les autres plugins ; pour le menu de dépôt, tout
     * clic dans le haut (les gestes y sont refaits par le menu sur les vrais objets).
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void verrou(InventoryClickEvent e) {
        MenuShop m = menu(e.getView());
        if (m != null && (!(m instanceof MenuDepot) || (e.getRawSlot() >= 0 && e.getRawSlot() < e.getView().getTopInventory().getSize()))) {
            e.setCancelled(true);
        }
    }

    /** Pareil pour un glisser qui touche le haut d'un menu de la boutique. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void verrouGlisser(InventoryDragEvent e) {
        if (menu(e.getView()) != null) {
            int taille = e.getView().getTopInventory().getSize();
            if (e.getRawSlots().stream().anyMatch(s -> s < taille)) {
                e.setCancelled(true);
            }
        }
    }

    /** Clé des copies affichées dans le menu de dépôt (elles portent leur prix et ne doivent jamais en sortir). */
    static NamespacedKey marqueAffichage(SHShop plugin) {
        return new NamespacedKey(plugin, "affichage");
    }

    /** Retire de l'inventaire et du curseur du joueur toute copie d'affichage du menu de dépôt. */
    void retirerCopies(Player p) {
        NamespacedKey marque = marqueAffichage(plugin);
        PlayerInventory inv = p.getInventory();
        ItemStack[] contenu = inv.getContents();
        for (int i = 0; i < contenu.length; i++) {
            ItemStack o = contenu[i];
            if (o != null && !o.isEmpty() && o.hasItemMeta() && o.getPersistentDataContainer().has(marque)) {
                inv.setItem(i, null);
            }
        }
        ItemStack curseur = p.getItemOnCursor();
        if (!curseur.isEmpty() && curseur.hasItemMeta() && curseur.getPersistentDataContainer().has(marque)) {
            p.setItemOnCursor(null);
        }
    }

    @EventHandler
    public void arrivee(PlayerJoinEvent e) {
        retirerCopies(e.getPlayer());
    }

    /** Shift + clic dans son inventaire avec le menu de dépôt ouvert : après les autres plugins, qui protègent certains objets. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void depot(InventoryClickEvent e) {
        if (menu(e.getView()) instanceof MenuDepot d && e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                && e.getRawSlot() >= e.getView().getTopInventory().getSize()) {
            d.deposerDepuisInventaire(e);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void glisser(InventoryDragEvent e) {
        MenuShop m = menu(e.getView());
        if (m == null) {
            return;
        }
        if (m instanceof MenuDepot d) {
            d.glisser(e);
            return;
        }
        int taille = e.getView().getTopInventory().getSize();
        if (e.getRawSlots().stream().anyMatch(s -> s < taille)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void fermeture(InventoryCloseEvent e) {
        if (menu(e.getView()) instanceof MenuDepot d && e.getPlayer() instanceof Player) {
            d.fermeture(e.getReason());
        }
    }

    /**
     * Mort avec le menu de dépôt ouvert : la liste des objets lâchés est faite avant que le menu se ferme. Les objets déposés
     * rejoignent donc les objets lâchés, ou l'inventaire quand il est gardé : jamais perdus. Après les autres plugins : une
     * mort annulée laisse le menu ouvert, et un plugin qui garde l'inventaire vide la liste des objets lâchés avant nous.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mort(PlayerDeathEvent e) {
        if (menu(e.getPlayer().getOpenInventory()) instanceof MenuDepot d) {
            d.mort(e);
        }
    }

    @EventHandler
    public void depart(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        derniereAction.remove(id);
        rachats.remove(id);
        plugin.actions().oublier(id);
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> plugin.rachats().sauvegarder(id));
        }
    }

    /** Arrêt du plugin : chaque menu ouvert est fermé ; le menu de dépôt rend ses objets. */
    public void fermerTout() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            MenuShop m = menu(p.getOpenInventory());
            if (m == null) {
                continue;
            }
            if (m instanceof MenuDepot d) {
                d.rendreTout();
            }
            p.closeInventory();
        }
    }

    /** Un menu de rachat vient de s'ouvrir : il sera rafraîchi chaque seconde tant qu'il est ouvert. */
    void rachatOuvert(Player p) {
        rachats.add(p.getUniqueId());
    }

    void rachatFerme(Player p) {
        rachats.remove(p.getUniqueId());
    }

    /** Toutes les secondes : comptes à rebours des menus de rachat ouverts (aucun travail s'il n'y en a pas). */
    public void rafraichirRachats() {
        if (rachats.isEmpty()) {
            return;
        }
        for (UUID id : rachats) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
                rachats.remove(id);
                continue;
            }
            plugin.surFilDuJoueur(p, () -> {
                if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuRachat r) {
                    r.rafraichir();
                } else {
                    rachats.remove(p.getUniqueId());
                }
            });
        }
    }
}
