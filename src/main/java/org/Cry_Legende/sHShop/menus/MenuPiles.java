package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Achat par piles (« Acheter plus ») : un bouton par nombre de piles, de « de » à « a » (menu.yml). Un bouton trop cher ou
 * trop gros pour la place du joueur est grisé, avec la raison.
 */
final class MenuPiles extends MenuShop {

    private final Menus menus;
    private final Article article;
    private final Runnable retour;
    private final int pile;
    private final Map<Integer, Integer> boutons = new HashMap<>();

    MenuPiles(SHShop plugin, Menus menus, Player joueur, Article article, Runnable retour) {
        super(plugin, joueur);
        this.menus = menus;
        this.article = article;
        this.retour = retour;
        this.pile = Math.max(1, article.materiau.getMaxStackSize());
        ConfigMenus.Piles p = plugin.fichiers().menus().piles;
        creer(p.lignes(), p.titre().replace("{objet}", plugin.actions().nom(article)));
    }

    @Override
    protected void remplir() {
        ConfigMenus.Piles p = plugin.fichiers().menus().piles;
        EtatPrix etat = plugin.prix().etat();
        MoteurPrix moteur = plugin.prix();
        double unite = moteur.achat(etat, article, moteur.modificateurs(joueur));
        double solde = plugin.economie().solde(joueur);
        int place = plugin.achats().place(joueur, article.prototype());
        int[] cases = p.cases();
        for (int n = p.de(), i = 0; n <= p.a() && i < cases.length; n++, i++) {
            int quantite = n * pile;
            double prix = MoteurPrix.total(Math.max(0, unite), quantite);
            String raison = prix > solde ? plugin.textes().texte("lore.piles-argent", "montant", Montants.nombre(prix - solde))
                    : quantite > place ? plugin.textes().texte("lore.piles-place", "quantite", Montants.nombre(quantite)) : null;
            DescriptionObjet d = raison == null ? p.bouton() : p.impossible();
            if (d == null) {
                continue;
            }
            String nN = String.valueOf(n);
            String prixTexte = Montants.nombre(prix);
            boolean une = n == 1 && !p.nomUnePile().isEmpty() && raison == null;
            List<Component> enPlus = raison == null ? null : List.of(Textes.objet(raison));
            int nb = n;
            inventaire.setItem(cases[i], d.construire(t -> texte((une && d.nom != null && t.equals(d.nom) ? p.nomUnePile() : t)
                            .replace("{n}", nN).replace("{quantite}", Montants.nombre(quantite)).replace("{prix}", prixTexte)),
                    article.materiau, enPlus, d.materiau == null ? Math.min(nb, 99) : 0, plugin.getLogger()));
            if (raison == null) {
                boutons.put(cases[i], quantite);
            }
        }
        if (p.retour() != null) {
            poser(p.retour(), objet(p.retour().objet(), null, null, 0));
        }
        remplissage(p.remplissage());
    }

    @Override
    public void clic(int slot, ClickType type) {
        ConfigMenus.Piles p = plugin.fichiers().menus().piles;
        if (sur(p.retour(), slot)) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, retour);
            return;
        }
        Integer quantite = boutons.get(slot);
        Article a = actuel(article);
        if (quantite == null || a == null) {
            return;
        }
        if (plugin.actions().acheter(joueur, a, quantite, "menu")) {
            menus.plusTard(joueur, retour);
        }
    }
}
