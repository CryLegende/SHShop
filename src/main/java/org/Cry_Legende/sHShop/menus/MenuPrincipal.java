package org.Cry_Legende.sHShop.menus;

import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.HashMap;
import java.util.Map;

/** Le menu principal (/shop) : catégories, commandes, recherche, bouton d'évènement. */
final class MenuPrincipal extends MenuShop {

    private final Menus menus;
    private final Map<Integer, ConfigMenus.Bouton> boutons = new HashMap<>();

    MenuPrincipal(SHShop plugin, Menus menus, Player joueur) {
        super(plugin, joueur);
        this.menus = menus;
        ConfigMenus.Principal p = plugin.fichiers().menus().principal;
        creer(p.lignes(), p.titre());
    }

    @Override
    protected void remplir() {
        ConfigMenus.Principal p = plugin.fichiers().menus().principal;
        String evenement = plugin.placeholders().evenement();
        for (ConfigMenus.Bouton b : p.boutons()) {
            if (b.siEvenement() && evenement.isEmpty()) {
                continue;
            }
            org.bukkit.inventory.ItemStack o = b.objet().construire(t -> texte(t.replace("{evenement}", evenement)), null, null, 0,
                    plugin.getLogger());
            for (int c : b.cases()) {
                if (c < inventaire.getSize()) {
                    inventaire.setItem(c, o);
                    boutons.put(c, b);
                }
            }
        }
        remplissage(p.remplissage());
    }

    @Override
    public void clic(int slot, ClickType type) {
        ConfigMenus.Bouton b = boutons.get(slot);
        if (b == null) {
            return;
        }
        if (b.categorie() != null) {
            Categorie c = plugin.prix().etat().catalogue.categorie(b.categorie());
            if (c == null) {
                plugin.textes().envoyer(joueur, "boutique.shop-inconnu");
                return;
            }
            menus.plusTard(joueur, () -> menus.ouvrirCategorie(joueur, c, 1, true));
        } else if ("recherche".equals(b.action())) {
            plugin.reglages().sonClic.jouer(joueur);
            menus.plusTard(joueur, () -> plugin.saisies().recherche(joueur));
        } else if (!b.commandes().isEmpty()) {
            plugin.reglages().sonClic.jouer(joueur);
            menus.plusTard(joueur, () -> lancer(b));
        }
    }

    /** Commandes d'un bouton : [joueur] par le joueur (sans évènement de commande), [console] par la console. */
    private void lancer(ConfigMenus.Bouton b) {
        for (String brute : b.commandes()) {
            String c = brute.strip();
            if (c.regionMatches(true, 0, "[console]", 0, 9)) {
                String commande = sansSlash(c.substring(9).strip()).replace("{joueur}", joueur.getName());
                Bukkit.getScheduler().runTask(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commande));
            } else {
                String commande = c.regionMatches(true, 0, "[joueur]", 0, 8) ? c.substring(8).strip() : c;
                joueur.performCommand(sansSlash(commande).replace("{joueur}", joueur.getName()));
            }
        }
    }

    private static String sansSlash(String c) {
        return c.startsWith("/") ? c.substring(1) : c;
    }
}
