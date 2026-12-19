package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.JetonsEvenement;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Le menu principal (/shop) : catégories, commandes, recherche, boutons d'évènement. Un bouton « si-evenement: true »
 * se pose une fois par évènement de prix actif (n-ième évènement dans sa n-ième case), avec l'icône de l'évènement, et
 * ouvre ses objets au clic ; « si-evenement: aucun » ne se montre que sans évènement (le prochain). Le bouton d'une
 * catégorie touchée par un évènement brille et reçoit la ligne lore.categorie-evenement.
 */
final class MenuPrincipal extends MenuShop {

    private final Menus menus;
    private final Map<Integer, ConfigMenus.Bouton> boutons = new HashMap<>();
    private final Map<Integer, Evenements.EvenementPrix> evenements = new HashMap<>();

    MenuPrincipal(SHShop plugin, Menus menus, Player joueur) {
        super(plugin, joueur);
        this.menus = menus;
        ConfigMenus.Principal p = plugin.fichiers().menus().principal;
        creer(p.lignes(), p.titre());
    }

    @Override
    protected void remplir() {
        ConfigMenus.Principal p = plugin.fichiers().menus().principal;
        List<Evenements.EvenementPrix> actifs = plugin.prix().etat().actifs;
        JetonsEvenement j = plugin.jetons();
        for (ConfigMenus.Bouton b : p.boutons()) {
            if (b.siEvenement()) {
                for (int i = 0; i < actifs.size() && i < b.cases().length; i++) {
                    Evenements.EvenementPrix e = actifs.get(i);
                    ItemStack o = construire(b, j.actif(e, joueur.getUniqueId(), joueur));
                    if (e.icone() != null && e.icone().isItem() && !e.icone().isAir()) {
                        o = o.withType(e.icone());
                    }
                    poser(b.cases()[i], o, b);
                    evenements.put(b.cases()[i], e);
                }
                continue;
            }
            if (b.siAucunEvenement()) {
                Map<String, String> prochain = j.prochainJetons();
                if (!actifs.isEmpty() || prochain.get("prochain").isEmpty()) {
                    continue;
                }
                ItemStack o = construire(b, prochain);
                for (int c : b.cases()) {
                    poser(c, o, b);
                }
                continue;
            }
            ItemStack o = construire(b, Map.of("evenement", nomsActifs(actifs)));
            if (b.categorie() != null) {
                o = marquerCategorie(o, b.categorie(), actifs);
            }
            for (int c : b.cases()) {
                poser(c, o, b);
            }
        }
        remplissage(p.remplissage());
    }

    private void poser(int c, ItemStack o, ConfigMenus.Bouton b) {
        if (c < inventaire.getSize()) {
            inventaire.setItem(c, o);
            boutons.put(c, b);
        }
    }

    private static String nomsActifs(List<Evenements.EvenementPrix> actifs) {
        StringBuilder s = new StringBuilder();
        for (Evenements.EvenementPrix e : actifs) {
            if (!s.isEmpty()) {
                s.append("&7, ");
            }
            s.append(e.nom());
        }
        return s.toString();
    }

    /** L'objet du bouton, ses textes remplis par les jetons ; une ligne de description dont un jeton est vide disparaît. */
    private ItemStack construire(ConfigMenus.Bouton b, Map<String, String> jetons) {
        ItemStack o = b.objet().construire(t -> {
            String l = JetonsEvenement.ligne(t, jetons);
            return texte(l == null ? "" : l);
        }, null, null, 0, plugin.getLogger());
        List<String> lore = b.objet().lore;
        if (lore.isEmpty()) {
            return o;
        }
        List<Component> lignes = new ArrayList<>(lore.size());
        for (String brute : lore) {
            String l = JetonsEvenement.ligne(brute, jetons);
            if (l != null) {
                lignes.add(Textes.objet(texte(l)));
            }
        }
        ItemMeta meta = o.getItemMeta();
        if (meta != null) {
            meta.lore(lignes);
            o.setItemMeta(meta);
        }
        return o;
    }

    /** Une catégorie qu'un évènement actif touche : le bouton brille et dit l'évènement. */
    private ItemStack marquerCategorie(ItemStack o, String categorie, List<Evenements.EvenementPrix> actifs) {
        List<Component> ajout = new ArrayList<>();
        for (Evenements.EvenementPrix e : actifs) {
            if (plugin.jetons().toucheCategorie(e, categorie)) {
                for (String l : plugin.textes().lignes("lore.categorie-evenement")) {
                    String x = JetonsEvenement.ligne(l, plugin.jetons().actif(e, joueur.getUniqueId(), joueur));
                    if (x != null) {
                        ajout.add(Textes.objet(texte(x)));
                    }
                }
            }
        }
        if (ajout.isEmpty()) {
            return o;
        }
        ItemMeta meta = o.getItemMeta();
        if (meta == null) {
            return o;
        }
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        lore.addAll(ajout);
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(true);
        o.setItemMeta(meta);
        return o;
    }

    @Override
    public void clic(int slot, ClickType type) {
        ConfigMenus.Bouton b = boutons.get(slot);
        if (b == null) {
            return;
        }
        Evenements.EvenementPrix e = evenements.get(slot);
        if (e != null) {
            plugin.reglages().sonClic.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirEvenement(joueur, e.id()));
        } else if (b.categorie() != null) {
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
