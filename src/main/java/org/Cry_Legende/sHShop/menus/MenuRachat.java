package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.boutique.Achats;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.Rachats;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Menu de rachat (/rachat) : les ventes récentes du joueur, de la plus récente à la plus ancienne. Clic : racheter une pile
 * au prix qu'elle a rapporté ; shift + clic : tout racheter. Le staff peut consulter le menu d'un joueur sans rien y
 * racheter. Le bouton Retour lance une commande (/shop par défaut).
 */
final class MenuRachat extends MenuShop {

    static final int PAR_PAGE = 45;

    private final Menus menus;
    private final UUID proprietaire;
    private final String nom;
    private final boolean consultation;
    private final int page;
    private final int pages;
    private List<Rachats.Vue> montrees = List.of();

    private MenuRachat(SHShop plugin, Menus menus, Player joueur, UUID proprietaire, String nom, boolean consultation, int page, int pages) {
        super(plugin, joueur);
        this.menus = menus;
        this.proprietaire = proprietaire;
        this.nom = nom;
        this.consultation = consultation;
        this.page = page;
        this.pages = pages;
        ConfigMenus.Rachat r = plugin.fichiers().menus().rachat;
        creer(6, (consultation ? r.titreAutre() : r.titre()).replace("{joueur}", nom).replace("{page}", String.valueOf(page + 1))
                .replace("{max}", String.valueOf(pages)));
    }

    /** Le menu, ou null (message envoyé) s'il n'y a rien à montrer. */
    static MenuRachat creer(SHShop plugin, Menus menus, Player joueur, UUID proprietaire, String nom, boolean consultation, int page) {
        List<Rachats.Vue> l = plugin.rachats().liste(proprietaire);
        if (l.isEmpty()) {
            plugin.textes().envoyer(joueur, consultation ? "rachat.vide-autre" : "rachat.vide", "joueur", nom);
            return null;
        }
        int pages = Math.max(1, (l.size() + PAR_PAGE - 1) / PAR_PAGE);
        return new MenuRachat(plugin, menus, joueur, proprietaire, nom, consultation, Math.clamp(page, 0, pages - 1), pages);
    }

    @Override
    public void ouvrir() {
        super.ouvrir();
        menus.rachatOuvert(joueur);
    }

    @Override
    protected void remplir() {
        afficher(plugin.rachats().liste(proprietaire));
    }

    private void afficher(List<Rachats.Vue> l) {
        ConfigMenus.Rachat r = plugin.fichiers().menus().rachat;
        int de = page * PAR_PAGE;
        int a = Math.min(l.size(), de + PAR_PAGE);
        montrees = de < a ? List.copyOf(l.subList(de, a)) : List.of();
        long maintenant = System.currentTimeMillis();
        for (int i = 0; i < PAR_PAGE; i++) {
            inventaire.setItem(i, i < montrees.size() ? icone(montrees.get(i), maintenant) : null);
        }
        for (int i = PAR_PAGE; i < 54; i++) {
            inventaire.setItem(i, null);
        }
        if (page > 0 && r.precedent() != null) {
            poser(r.precedent(), objet(r.precedent().objet(), null, null, 0));
        }
        if (page < pages - 1 && r.suivant() != null) {
            poser(r.suivant(), objet(r.suivant().objet(), null, null, 0));
        }
        String minutes = String.valueOf(plugin.reglages().rachatMinutes);
        if (r.info() != null) {
            ItemStack info = (consultation ? r.infoAutre() : r.info().objet()).construire(t -> texte(t.replace("{minutes}", minutes)), null,
                    null, 0, plugin.getLogger());
            poser(r.info(), info);
        }
        if (caseRetour() >= 0) {
            poser(r.retour(), objet(r.retour().objet(), null, null, 0));
        }
    }

    /** Case du bouton Retour, ou -1 sans commande ou si un autre bouton occupe sa case. */
    private int caseRetour() {
        ConfigMenus.Rachat r = plugin.fichiers().menus().rachat;
        if (r.retour() == null || r.retour().commande() == null || r.retour().commande().isBlank()) {
            return -1;
        }
        int c = r.retour().premiere();
        if ((r.precedent() != null && c == r.precedent().premiere()) || (r.suivant() != null && c == r.suivant().premiere())
                || (r.info() != null && c == r.info().premiere())) {
            return -1;
        }
        return c;
    }

    private ItemStack icone(Rachats.Vue v, long maintenant) {
        ConfigMenus.Rachat r = plugin.fichiers().menus().rachat;
        ItemStack icone = v.modele().clone();
        int pile = Math.max(1, v.modele().getMaxStackSize());
        int premier = Math.min(v.quantite(), pile);
        icone.setAmount(Math.min(premier, 99));
        List<Component> lore = new ArrayList<>();
        ItemMeta meta = icone.getItemMeta();
        if (meta.hasLore() && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        String temps = duree(v.expire() - maintenant);
        for (String l : consultation ? r.loreEntreeAutre() : r.loreEntree()) {
            lore.add(Textes.objet(Textes.remplacer(l, "quantite", Montants.nombre(v.quantite()), "montant", Montants.nombre(v.prix()),
                    "pile", Montants.nombre(premier), "prix-pile", Montants.nombre(v.prixDe(premier)), "temps", temps)));
        }
        meta.lore(lore);
        icone.setItemMeta(meta);
        return icone;
    }

    private String duree(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s >= 3600) {
            return plugin.textes().texte("temps.heures", "h", String.valueOf(s / 3600), "m", String.format("%02d", (s % 3600) / 60));
        }
        return plugin.textes().texte("temps.minutes", "m", String.valueOf(s / 60), "s", String.format("%02d", s % 60));
    }

    /** Toutes les secondes : comptes à rebours et contenu ; rouvert si le nombre de pages a changé, fermé s'il est vide. */
    void rafraichir() {
        if (joueur.getOpenInventory().getTopInventory().getHolder(false) != this) {
            menus.rachatFerme(joueur);
            return;
        }
        List<Rachats.Vue> l = plugin.rachats().liste(proprietaire);
        if (l.isEmpty()) {
            joueur.closeInventory();
            return;
        }
        int n = Math.max(1, (l.size() + PAR_PAGE - 1) / PAR_PAGE);
        if (n != pages) {
            menus.ouvrirRachat(joueur, proprietaire, nom, consultation, Math.min(page, n - 1));
            return;
        }
        afficher(l);
    }

    @Override
    public void clic(int slot, ClickType type) {
        if (type != ClickType.LEFT && type != ClickType.RIGHT && type != ClickType.SHIFT_LEFT && type != ClickType.SHIFT_RIGHT) {
            return;
        }
        ConfigMenus.Rachat r = plugin.fichiers().menus().rachat;
        if (slot == caseRetour()) {
            plugin.reglages().sonNavigation.jouer(joueur);
            String commande = r.retour().commande().strip();
            menus.plusTard(joueur, () -> joueur.performCommand(commande.startsWith("/") ? commande.substring(1) : commande));
        } else if (r.precedent() != null && slot == r.precedent().premiere() && page > 0) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirRachat(joueur, proprietaire, nom, consultation, page - 1));
        } else if (r.suivant() != null && slot == r.suivant().premiere() && page < pages - 1) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirRachat(joueur, proprietaire, nom, consultation, page + 1));
        } else if (slot < PAR_PAGE && slot < montrees.size() && !consultation && joueur.getUniqueId().equals(proprietaire)) {
            racheter(montrees.get(slot), type.isShiftClick());
        }
    }

    /**
     * Rachat : la place d'abord, puis le lot est retiré de l'entrée (un double clic ne trouve plus rien), puis payé ; un
     * paiement refusé remet le lot. Les objets ne sont donnés qu'une fois payés.
     */
    private void racheter(Rachats.Vue v, boolean tout) {
        int pile = Math.max(1, v.modele().getMaxStackSize());
        int voulu = tout ? v.quantite() : Math.min(v.quantite(), pile);
        // inventaire porté d'un autre plugin (arène, parcours) : les objets disparaîtraient quand il le remettrait
        if (!plugin.pages().pagesOuvertes(joueur) || plugin.fermeture(joueur) != null) {
            refus("rachat.indisponible-ici");
            return;
        }
        if (!plugin.economie().prete()) {
            refus("commun.indisponible");
            return;
        }
        if (plugin.achats().place(joueur, v.modele()) < voulu) {
            refus("rachat.pas-de-place", "quantite", Montants.nombre(voulu));
            return;
        }
        Rachats.Pris pris = plugin.rachats().prendre(joueur.getUniqueId(), v.id(), voulu);
        if (pris == null) {
            rafraichir();
            return;
        }
        boolean assez;
        boolean preleve;
        try {
            assez = plugin.economie().a(joueur, pris.cout());
            preleve = assez && plugin.economie().prelever(joueur, pris.cout());
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Paiement du rachat de " + joueur.getName() + " en erreur", e);
            assez = true;
            preleve = false;
        }
        if (!assez) {
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            refus("rachat.pas-assez-argent", "montant", Montants.nombre(pris.cout()));
            return;
        }
        if (!preleve) {
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            refus("rachat.erreur");
            return;
        }
        try {
            plugin.pages().donner(joueur, Achats.piles(pris.modele(), pris.quantite()));
        } catch (RuntimeException | LinkageError e) {
            // rien n'a pu être donné : argent rendu et lot remis
            plugin.economie().verser(joueur, pris.cout());
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            plugin.getLogger().log(Level.SEVERE, "Rachat de " + joueur.getName() + " non livré, remboursé", e);
            refus("rachat.erreur");
            return;
        }
        plugin.achats().noter(joueur, plugin.prix().etat().catalogue.pourVente(pris.modele(), null), pris.modele(), pris.quantite(),
                pris.cout(), "rachat", Journal.Type.RACHAT);
        plugin.reglages().sonRachat.jouer(joueur);
        plugin.textes().envoyer(joueur, "rachat.fait", "quantite", Montants.nombre(pris.quantite()),
                "objet", plugin.noms().francais(pris.modele().getType()), "montant", Montants.nombre(pris.cout()));
        rafraichir();
    }

    private void refus(String cle, String... remplacements) {
        plugin.textes().envoyer(joueur, cle, remplacements);
        plugin.reglages().sonRefus.jouer(joueur);
    }
}
