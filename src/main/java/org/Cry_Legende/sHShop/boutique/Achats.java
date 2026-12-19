package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.api.SHShopAchatEvent;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * Les achats : l'argent d'abord, puis la place (inventaire porté et, avec SHInventoryPages, les autres pages) ; ensuite le
 * prélèvement et le don. Un don qui échoue rend l'argent. À appeler sur le fil du joueur.
 */
public final class Achats {

    public enum Statut { OK, PAS_ARGENT, PAS_DE_PLACE, IMPOSSIBLE, ECONOMIE_ABSENTE, ERREUR }

    /** Statut, quantité et montant (payé, ou demandé quand l'argent manque). */
    public record Resultat(Statut statut, int quantite, double montant) {
        public boolean ok() {
            return statut == Statut.OK;
        }
    }

    private final SHShop plugin;

    public Achats(SHShop plugin) {
        this.plugin = plugin;
    }

    /** Exemplaires de {@code objet} que les 36 cases de rangement de l'inventaire porté peuvent encore recevoir. */
    public static int placeInventaire(Player p, ItemStack objet) {
        int pile = Math.max(1, objet.getMaxStackSize());
        int libre = 0;
        ItemStack[] contenu = p.getInventory().getStorageContents();
        for (ItemStack o : contenu) {
            if (o == null || o.isEmpty()) {
                libre += pile;
            } else if (o.isSimilar(objet)) {
                libre += Math.max(0, pile - o.getAmount());
            }
        }
        return libre;
    }

    /** Place pour un achat : inventaire porté et autres pages avec SHInventoryPages, sinon l'inventaire porté. */
    public int place(Player p, ItemStack objet) {
        int pages = plugin.pages().placeLibre(p, objet);
        return pages >= 0 ? pages : placeInventaire(p, objet);
    }

    /** Prix d'achat d'une unité pour ce joueur (prix normal une fois son plafond d'évènement atteint), ou -1. */
    public double unite(Player p, EtatPrix etat, Article a) {
        return plugin.bonus().uniteAchat(p.getUniqueId(), etat, a, plugin.prix().modificateurs(p));
    }

    /** Ce que « Remplir l'inventaire » achèterait : autant que la place de l'inventaire porté et l'argent le permettent. */
    public int quantiteRemplir(Player p, EtatPrix etat, Article a) {
        double unite = unite(p, etat, a);
        if (unite < 0) {
            return 0;
        }
        long q = Math.min(plugin.reglages().remplirMaximum, placeInventaire(p, a.prototype()));
        double solde = plugin.economie().solde(p);
        if (unite > 0) {
            q = Math.min(q, (long) Math.floor(solde / unite));
        }
        while (q > 0 && MoteurPrix.total(unite, q) > solde) {
            q--;
        }
        return (int) Math.max(0, q);
    }

    public Resultat acheter(Player p, EtatPrix etat, Article a, int quantite, String canal) {
        if (!a.achetable() || quantite <= 0) {
            return new Resultat(Statut.IMPOSSIBLE, 0, 0);
        }
        Economie eco = plugin.economie();
        if (!eco.prete()) {
            return new Resultat(Statut.ECONOMIE_ABSENTE, 0, 0);
        }
        if (plugin.prix().achat(etat, a, plugin.prix().modificateurs(p)) < 0) {
            return new Resultat(Statut.IMPOSSIBLE, 0, 0);
        }
        // économie d'un évènement de prix limitée au plafond du joueur : estimée pour les contrôles, prise juste avant le
        // prélèvement, rendue si l'achat n'aboutit pas
        Bonus bonus = plugin.bonus();
        double[] mods = plugin.prix().modificateurs(p);
        double total = bonus.achat(p.getUniqueId(), etat, a, mods, quantite, canal, false).montant();
        if (!eco.a(p, total)) {
            return new Resultat(Statut.PAS_ARGENT, quantite, total);
        }
        ItemStack proto = a.prototype();
        if (place(p, proto) < quantite) {
            return new Resultat(Statut.PAS_DE_PLACE, quantite, total);
        }
        Bonus.Ajuste economie = bonus.achat(p.getUniqueId(), etat, a, mods, quantite, canal, true);
        total = economie.montant();
        if (!eco.a(p, total)) {
            bonus.annuler(p.getUniqueId(), economie);
            return new Resultat(Statut.PAS_ARGENT, quantite, total);
        }
        double avant = eco.solde(p);
        boolean preleve;
        try {
            preleve = eco.prelever(p, total);
        } catch (RuntimeException e) {
            // l'économie a levé : le solde dit si l'argent est parti
            preleve = eco.solde(p) <= avant - total + 0.005;
            plugin.getLogger().log(Level.SEVERE, "Prélèvement de l'achat de " + p.getName() + " en erreur ("
                    + (preleve ? "prélevé quand même" : "non prélevé") + ")", e);
        }
        if (!preleve) {
            bonus.annuler(p.getUniqueId(), economie);
            return new Resultat(Statut.ERREUR, quantite, total);
        }
        try {
            plugin.pages().donner(p, piles(proto, quantite));
        } catch (RuntimeException | LinkageError e) {
            // rien n'a pu être donné : argent rendu
            eco.verser(p, total);
            bonus.annuler(p.getUniqueId(), economie);
            plugin.getLogger().log(Level.SEVERE, "Achat de " + quantite + " " + a.cle + " par " + p.getName() + " non livré, remboursé", e);
            return new Resultat(Statut.ERREUR, quantite, total);
        }
        noter(p, a, proto, quantite, total, canal, Journal.Type.ACHAT);
        if (economie.plafondAtteint()) {
            plugin.annoncerPlafond(p, economie.evenement());
        }
        return new Resultat(Statut.OK, quantite, total);
    }

    /** Journal et évènement d'un achat payé (rachat compris). */
    public void noter(Player p, Article a, ItemStack objet, int quantite, double total, String canal, Journal.Type type) {
        String cle = a != null ? a.cle : "?:" + objet.getType().name().toLowerCase(java.util.Locale.ROOT);
        plugin.journal().noter(new Journal.Mouvement(System.currentTimeMillis(), plugin.totaux().aujourdhui(), p.getUniqueId(), p.getName(),
                type, canal, cle, objet.getType().name(), quantite, total, total, true));
        if (SHShopAchatEvent.getHandlerList().getRegisteredListeners().length > 0) {
            Bukkit.getPluginManager().callEvent(new SHShopAchatEvent(p, cle, objet.asOne(), quantite, total, canal));
        }
    }

    /** {@code quantite} objets en piles de taille normale. */
    public static ItemStack[] piles(ItemStack modele, int quantite) {
        int taille = Math.max(1, modele.getMaxStackSize());
        List<ItemStack> out = new ArrayList<>();
        int reste = quantite;
        while (reste > 0) {
            int n = Math.min(taille, reste);
            out.add(modele.asQuantity(n));
            reste -= n;
        }
        return out.toArray(ItemStack[]::new);
    }
}
