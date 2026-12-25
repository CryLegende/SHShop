package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.boutique.Panier;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.Cry_Legende.socle.Voile;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Menu de quantité d'un article, à l'achat ou à la vente : fixer 1, -10, -1, +1, +10, fixer 16 ou 64 (selon la taille de pile
 * de l'objet), valider, tout vendre (vente), acheter plus (achat, menu des piles), quantité précise (dialogue) et remplir
 * l'inventaire (achat). Après une transaction réussie, retour au menu d'où le joueur vient.
 */
final class MenuQuantite extends MenuShop {

    private final Menus menus;
    private final ConfigMenus.Quantite q;
    private final Article article;
    private final boolean achat;
    private final Runnable retour;
    private final int pile;
    private int quantite;

    MenuQuantite(SHShop plugin, Menus menus, Player joueur, Article article, boolean achat, int quantite, Runnable retour) {
        super(plugin, joueur);
        this.menus = menus;
        this.article = article;
        this.achat = achat;
        this.retour = retour;
        this.pile = Math.max(1, article.materiau.getMaxStackSize());
        this.quantite = Math.clamp(quantite, 1, pile);
        // les cases restent celles de l'ouverture, même si menu.yml est relu entre-temps
        this.q = plugin.fichiers().menus().quantite;
        creer(q.lignes(), (achat ? q.titreAchat() : q.titreVente()).replace("{objet}", plugin.actions().nom(article)));
    }

    @Override
    protected void remplir() {
        EtatPrix etat = plugin.prix().etat();
        Article article = etat.resoudre(this.article);
        if (article == null) {
            return;
        }
        MoteurPrix moteur = plugin.prix();
        double[] mods = moteur.modificateurs(joueur);
        double unite = achat ? moteur.achat(etat, article, mods) : moteur.vente(etat, article, mods);
        String prix = Montants.nombre(total(etat, article, mods, unite, quantite));
        List<Component> lore = new ArrayList<>();
        for (String l : achat ? q.loreAchat() : q.loreVente()) {
            lore.add(Textes.objet(l.replace("{prix}", prix)));
        }
        if (q.caseObjet() < inventaire.getSize()) {
            inventaire.setItem(q.caseObjet(), objet(article.objet, article.materiau, lore, Math.min(quantite, 99)));
        }
        if (pile > 1) {
            for (String id : List.of("definir-1", "retirer-10", "retirer-1", "ajouter-1", "ajouter-10")) {
                poser(q.bouton(id), null);
            }
            if (pile == 16) {
                poser(q.bouton("definir-16"), null);
            } else if (pile >= 64) {
                poser(q.bouton("definir-64"), null);
            }
        }
        poser(q.bouton(achat ? "acheter" : "vendre"), null);
        poser(q.bouton("precise"), null);
        if (achat) {
            if (joueur.hasPermission("shshop.acheter.piles")) {
                poser(q.bouton("acheter-plus"), null);
            }
            int remplir = plugin.achats().quantiteRemplir(joueur, etat, article);
            ConfigMenus.Bouton r = q.bouton("remplir");
            if (r != null) {
                String total = Montants.nombre(total(etat, article, mods, unite, remplir));
                posePrepare(r, t -> t.replace("{quantite}", Montants.nombre(remplir)).replace("{prix}", total), remplir <= 0);
            }
        } else {
            ConfigMenus.Bouton t = q.bouton("tout-vendre");
            if (t != null) {
                Panier p = plugin.ventes().lireInventaire(joueur, etat, article, -1, false);
                String total = Montants.nombre(total(etat, article, mods, unite, p.quantite()));
                posePrepare(t, x -> x.replace("{prix}", total), p.quantite() <= 0);
            }
        }
        poser(q.bouton("retour"), null);
        remplissage(q.remplissage());
    }

    /**
     * Pose un bouton de menu.yml (son objet construit pour le joueur, {@code avant} appliqué à chaque texte). {@code rien} : il ne
     * vendrait ou n'achèterait rien, il se voile.
     */
    private void posePrepare(ConfigMenus.Bouton b, java.util.function.UnaryOperator<String> avant, boolean rien) {
        ItemStack o = b.objet().construire(t -> texte(avant.apply(t)), null, null, 0, plugin.getLogger());
        super.poser(b, rien ? Voile.poser(joueur, Voile.sansClic(o), null) : o);
    }

    @Override
    protected void poser(ConfigMenus.Bouton b, ItemStack objet) {
        if (b != null) {
            super.poser(b, objet != null ? objet : objet(b.objet(), null, null, 0));
        }
    }

    @Override
    public void clic(int slot, ClickType type) {
        Article a = actuel(article);
        if (a == null) {
            menus.plusTard(joueur, joueur::closeInventory);
            return;
        }
        int avant = quantite;
        if (pile > 1) {
            if (sur(q.bouton("definir-1"), slot)) {
                quantite = 1;
            } else if (sur(q.bouton("retirer-10"), slot)) {
                quantite = Math.max(1, quantite - 10);
            } else if (sur(q.bouton("retirer-1"), slot)) {
                quantite = Math.max(1, quantite - 1);
            } else if (sur(q.bouton("ajouter-1"), slot)) {
                quantite = Math.min(pile, quantite + 1);
            } else if (sur(q.bouton("ajouter-10"), slot)) {
                quantite = Math.min(pile, quantite + 10);
            } else if (pile == 16 && sur(q.bouton("definir-16"), slot)) {
                quantite = 16;
            } else if (pile >= 64 && sur(q.bouton("definir-64"), slot)) {
                quantite = 64;
            }
        }
        if (quantite != avant) {
            plugin.reglages().sonClic.jouer(joueur);
            inventaire.clear();
            remplir();
            return;
        }
        if (sur(q.bouton(achat ? "acheter" : "vendre"), slot)) {
            boolean fait = achat ? plugin.actions().acheter(joueur, a, quantite, "menu") : plugin.actions().vendreQuantite(joueur, a, quantite, "menu");
            if (fait) {
                menus.plusTard(joueur, retour);
            }
        } else if (!achat && sur(q.bouton("tout-vendre"), slot)) {
            if (plugin.actions().vendreArticle(joueur, a, "menu", "vente.article-tout")) {
                menus.plusTard(joueur, retour);
            }
        } else if (achat && sur(q.bouton("acheter-plus"), slot) && joueur.hasPermission("shshop.acheter.piles")) {
            plugin.reglages().sonClic.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirPiles(joueur, a, retour));
        } else if (achat && sur(q.bouton("remplir"), slot)) {
            int n = plugin.achats().quantiteRemplir(joueur, plugin.prix().etat(), a);
            // rien ne tient ou rien n'est payable : l'achat d'une unité dit pourquoi
            if (plugin.actions().acheter(joueur, a, Math.max(1, n), "menu")) {
                menus.plusTard(joueur, retour);
            }
        } else if (sur(q.bouton("precise"), slot)) {
            plugin.reglages().sonClic.jouer(joueur);
            menus.plusTard(joueur, () -> plugin.saisies().quantite(joueur, a, achat, retour, () -> menus.ouvrirQuantite(joueur, a, achat, quantite, retour)));
        } else if (sur(q.bouton("retour"), slot)) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, retour);
        }
    }

    /** Prix de {@code n} unités pour ce joueur, bonus d'évènement limité à son plafond (comme à l'achat ou à la vente). */
    private double total(EtatPrix etat, Article article, double[] mods, double unite, long n) {
        if (unite <= 0 || n <= 0) {
            return MoteurPrix.total(Math.max(0, unite), n);
        }
        return achat ? plugin.bonus().achat(joueur.getUniqueId(), etat, article, mods, n, "menu", false).montant()
                : plugin.bonus().vente(joueur.getUniqueId(), etat, article, mods, MoteurPrix.total(unite, n), "menu", false).montant();
    }
}
