package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.boutique.Panier;
import org.Cry_Legende.sHShop.boutique.Ventes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.catalogue.DescriptionObjet;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.Cry_Legende.socle.Voile;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu de dépôt (/vendre seul) : le joueur y dépose ses objets comme dans un coffre, voit ce que rapporte chaque pile et le
 * total, puis vend en fermant le menu ou par le bouton. Les vrais objets sont gardés à part ; l'inventaire affiché ne
 * contient que des copies qui portent leur prix, marquées, qui ne quittent jamais le menu : un vrai objet n'est jamais
 * modifié, et chaque clic du menu est annulé puis refait ici sur les vrais objets. Le menu fermé autrement que par le joueur
 * (mort, déconnexion, téléportation, arrêt du serveur) rend tout sans vendre. Les objets ne sont vendus ou rendus qu'une fois.
 */
final class MenuDepot extends MenuShop {

    private final Menus menus;
    private final NamespacedKey marque;
    private final ItemStack[] objets;
    private final Article[] articles;
    private final double[] prix;
    private final int caseValider;
    private final int caseAnnuler;
    private double[] mods;
    /** Fermeture demandée : plus aucun clic n'est pris. */
    private boolean fermeture;
    /** Choix fait par un bouton : vrai = vendre, faux = reprendre, null = aucun. */
    private Boolean choix;
    /** Les objets ont été vendus ou rendus. */
    private boolean regle;

    MenuDepot(SHShop plugin, Menus menus, Player joueur) {
        super(plugin, joueur);
        this.menus = menus;
        this.marque = Menus.marqueAffichage(plugin);
        ConfigMenus.Depot d = plugin.fichiers().menus().depot;
        int depot = (d.lignes() - 1) * 9;
        this.objets = new ItemStack[depot];
        this.articles = new Article[depot];
        this.prix = new double[depot];
        this.caseValider = depot + d.colonneValider() - 1;
        this.caseAnnuler = depot + d.colonneAnnuler() - 1;
        this.mods = plugin.prix().modificateurs(joueur);
        creer(d.lignes(), d.titre());
    }

    @Override
    protected void remplir() {
        ConfigMenus.Depot d = plugin.fichiers().menus().depot;
        if (d.remplissage() != null) {
            ItemStack r = Voile.net(objet(d.remplissage(), null, null, 0));
            for (int i = objets.length; i < inventaire.getSize(); i++) {
                inventaire.setItem(i, r);
            }
        }
        if (caseAnnuler != caseValider) {
            inventaire.setItem(caseAnnuler, Voile.net(objet(d.annuler(), null, null, 0)));
        }
        total();
    }

    @Override
    public void clic(int slot, ClickType type) {
        // les clics du dépôt passent par clic(InventoryClickEvent)
    }

    private boolean marquee(ItemStack o) {
        return o != null && !o.isEmpty() && o.hasItemMeta() && o.getPersistentDataContainer().has(marque);
    }

    private boolean depot(int slot) {
        return slot >= 0 && slot < objets.length;
    }

    private boolean vide() {
        for (ItemStack o : objets) {
            if (o != null) {
                return false;
            }
        }
        return true;
    }

    /** Vrai objet de cette case (une copie), ou null. */
    private ItemStack prendre(int slot) {
        return objets[slot] == null ? null : objets[slot].clone();
    }

    /** Ouvert, le menu voile dans l'inventaire du joueur ce qui ne se vend pas. */
    @Override
    public void ouvrir() {
        super.ouvrir();
        if (plugin.fichiers().menus().depot.voilerInvendable() && joueur.getOpenInventory().getTopInventory().getHolder(false) == this) {
            plugin.voile().montrer(joueur, this::seVend);
        }
    }

    /** Vrai si cet objet rapporterait quelque chose : une copie du dépôt, d'après son vrai objet, ou un objet du joueur. */
    private boolean seVend(ItemStack objet) {
        if (marquee(objet)) {
            Integer slot = objet.getPersistentDataContainer().get(marque, PersistentDataType.INTEGER);
            return slot != null && depot(slot) && articles[slot] != null;
        }
        EtatPrix etat = plugin.prix().etat();
        return prixUnite(etat, articleVendu(etat, objet)) > 0;
    }

    /** L'article que cet objet est pour une vente, null s'il ne se vend pas ou si sa vente est protégée. */
    private Article articleVendu(EtatPrix etat, ItemStack objet) {
        Article a = etat.catalogue.pourVente(objet, joueur);
        return a != null && plugin.ventes().protege(a, objet) ? null : a;
    }

    private double prixUnite(EtatPrix etat, Article a) {
        return a == null ? -1 : plugin.prix().vente(etat, a, mods, plugin.bonus().possible(joueur.getUniqueId(), etat, a));
    }

    /** Pose ce vrai objet (ou vide la case) ; l'article n'est cherché que si la sorte d'objet change. */
    private void poserObjet(int slot, ItemStack objet) {
        ItemStack avant = objets[slot];
        objets[slot] = objet == null || objet.isEmpty() ? null : objet.clone();
        EtatPrix etat = plugin.prix().etat();
        if (objets[slot] == null) {
            articles[slot] = null;
        } else if (avant == null || !avant.isSimilar(objets[slot]) || !etat.contient(articles[slot])) {
            articles[slot] = articleVendu(etat, objets[slot]);
        }
        double unite = objets[slot] == null ? -1 : prixUnite(etat, articles[slot]);
        if (unite <= 0) {
            // ne rapporte rien (évènement, modificateur) : montré comme invendable
            articles[slot] = null;
        }
        prix[slot] = unite <= 0 ? 0 : MoteurPrix.total(unite, objets[slot].getAmount());
        inventaire.setItem(slot, objets[slot] == null ? null : copieAffichee(slot));
        total();
    }

    /** Copie affichée : l'objet et, dans sa description, ce que rapporte cette pile. */
    private ItemStack copieAffichee(int slot) {
        ConfigMenus.Depot d = plugin.fichiers().menus().depot;
        ItemStack copie = objets[slot].clone();
        ItemMeta meta = copie.getItemMeta();
        List<Component> lore = new ArrayList<>();
        if (meta.hasLore() && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        String p = Montants.nombre(prix[slot]);
        for (String l : articles[slot] == null ? d.loreInvendable() : d.lorePile()) {
            lore.add(Textes.objet(l.replace("{prix}", p)));
        }
        meta.lore(lore);
        meta.setHideTooltip(false);
        meta.getPersistentDataContainer().set(marque, PersistentDataType.INTEGER, slot);
        copie.setItemMeta(meta);
        return copie;
    }

    /** Bouton de validation : ce que rapporte tout ce qui est déposé (et le barème quand il s'applique). */
    private void total() {
        ConfigMenus.Depot d = plugin.fichiers().menus().depot;
        // total comme à la vente faite : bonus d'évènement retiré ou limité au plafond du joueur, une fois pour tout le dépôt
        boolean rien = true;
        EtatPrix etat = plugin.prix().etat();
        java.util.List<org.Cry_Legende.sHShop.boutique.Bonus.Ligne> lignes = new ArrayList<>();
        for (int i = 0; i < objets.length; i++) {
            if (articles[i] != null && objets[i] != null) {
                double u = plugin.prix().vente(etat, articles[i], mods);
                if (u > 0) {
                    lignes.add(new org.Cry_Legende.sHShop.boutique.Bonus.Ligne(articles[i], MoteurPrix.total(u, objets[i].getAmount())));
                }
                rien = false;
            }
        }
        double total = plugin.bonus().estimer(joueur.getUniqueId(), etat, mods, lignes, "depot");
        String t = Montants.nombre(MoteurPrix.arrondir(total));
        List<Component> enPlus = new ArrayList<>();
        Bareme b = plugin.reglages().bareme;
        double jour = plugin.totaux().brut(joueur.getUniqueId());
        Bareme.Tranche tranche = rien ? null : b.tranche(jour + total);
        if (tranche != null) {
            for (String l : plugin.textes().lignes("lore.bareme", "total", Montants.nombre(jour), "seuil", Montants.nombre(tranche.aPartirDe()),
                    "taux", Montants.nombre(tranche.taux() * 100))) {
                enPlus.add(Textes.objet(l));
            }
        }
        DescriptionObjet bouton = rien ? d.validerVide() : d.valider();
        // les boutons restent nets même si le joueur a sur lui un objet de leur type qui ne se vend pas
        inventaire.setItem(caseValider, voiler(bouton, Voile.net(bouton.construire(x -> texte(x.replace("{total}", t)), null, enPlus, 0,
                plugin.getLogger()))));
    }

    /** Dépose autant que possible : piles du même objet d'abord, puis cases vides. Rend ce qui reste, ou null. */
    private ItemStack deposer(ItemStack objet) {
        int max = objet.getMaxStackSize();
        int reste = objet.getAmount();
        for (int i = 0; i < objets.length && reste > 0; i++) {
            if (objets[i] == null || objets[i].getAmount() >= max || !objets[i].isSimilar(objet)) {
                continue;
            }
            int n = Math.min(reste, max - objets[i].getAmount());
            poserObjet(i, objets[i].asQuantity(objets[i].getAmount() + n));
            reste -= n;
        }
        for (int i = 0; i < objets.length && reste > 0; i++) {
            if (objets[i] != null) {
                continue;
            }
            int n = Math.min(reste, max);
            poserObjet(i, objet.asQuantity(n));
            reste -= n;
        }
        return reste == 0 ? null : objet.asQuantity(reste);
    }

    // ------------------------------------------------------------------ clics

    /** Clic avec le menu ouvert (priorité la plus basse) : dans le haut, annulé puis refait sur les vrais objets. */
    void clic(InventoryClickEvent e) {
        if (e.getWhoClicked() != joueur) {
            e.setCancelled(true);
            return;
        }
        int slot = e.getRawSlot();
        if (fermeture) {
            e.setCancelled(true);
            return;
        }
        if (slot < 0 || slot >= inventaire.getSize()) {
            // une copie d'affichage n'a rien à faire hors du menu : retirée si elle y apparaît
            if (marquee(e.getCurrentItem())) {
                e.setCancelled(true);
                e.setCurrentItem(null);
            }
            return;
        }
        boolean refuse = e.isCancelled();
        e.setCancelled(true);
        if (refuse) {
            return;
        }
        if (slot == caseValider) {
            if (!vide()) {
                fermer(true);
            }
        } else if (slot == caseAnnuler) {
            plugin.reglages().sonNavigation.jouer(joueur);
            fermer(false);
        } else if (depot(slot)) {
            switch (e.getClick()) {
                case LEFT -> clicGauche(slot);
                case RIGHT -> clicDroit(slot);
                case SHIFT_LEFT, SHIFT_RIGHT -> reprendre(slot);
                default -> {
                    // touches de la barre d'action, main secondaire, jet et double clic : sans effet dans le menu
                }
            }
        }
    }

    /** Shift + clic dans son inventaire : dépose la pile (après les autres plugins, qui protègent certains objets). */
    void deposerDepuisInventaire(InventoryClickEvent e) {
        e.setCancelled(true);
        ItemStack o = e.getCurrentItem();
        if (fermeture || e.getWhoClicked() != joueur || o == null || o.isEmpty()) {
            return;
        }
        e.setCurrentItem(deposer(o.clone()));
    }

    /** Glisser dans le menu : annulé, puis refait au tick suivant si le joueur tient toujours le même objet. */
    void glisser(InventoryDragEvent e) {
        int taille = inventaire.getSize();
        if (e.getRawSlots().stream().noneMatch(s -> s < taille)) {
            return;
        }
        boolean refuse = e.isCancelled() || fermeture || e.getWhoClicked() != joueur;
        e.setCancelled(true);
        if (refuse) {
            return;
        }
        Map<Integer, Integer> quantites = new HashMap<>();
        e.getNewItems().forEach((s, o) -> {
            if (depot(s) && objets[s] == null) {
                quantites.put(s, o.getAmount());
            }
        });
        ItemStack tenu = e.getOldCursor().clone();
        if (quantites.isEmpty() || tenu.isEmpty()) {
            return;
        }
        joueur.getScheduler().run(plugin, t -> {
            ItemStack curseur = joueur.getItemOnCursor().clone();
            if (fermeture || joueur.getOpenInventory().getTopInventory().getHolder(false) != this || !curseur.equals(tenu)) {
                return;
            }
            int reste = curseur.getAmount();
            for (Map.Entry<Integer, Integer> q : quantites.entrySet()) {
                int n = Math.min(reste, q.getValue());
                if (n <= 0 || objets[q.getKey()] != null) {
                    continue;
                }
                poserObjet(q.getKey(), curseur.asQuantity(n));
                reste -= n;
            }
            joueur.setItemOnCursor(reste == 0 ? null : curseur.asQuantity(reste));
        }, null);
    }

    private void clicGauche(int slot) {
        ItemStack curseur = joueur.getItemOnCursor().clone();
        ItemStack range = prendre(slot);
        if (curseur.isEmpty()) {
            if (range == null) {
                return;
            }
            poserObjet(slot, null);
            joueur.setItemOnCursor(range);
            return;
        }
        int max = curseur.getMaxStackSize();
        if (range == null || range.isSimilar(curseur)) {
            int deja = range == null ? 0 : range.getAmount();
            int n = Math.min(curseur.getAmount(), max - deja);
            if (n > 0) {
                deplacer(slot, curseur, deja, n);
            }
        } else {
            echanger(slot, curseur, range);
        }
    }

    private void clicDroit(int slot) {
        ItemStack curseur = joueur.getItemOnCursor().clone();
        ItemStack range = prendre(slot);
        if (curseur.isEmpty()) {
            if (range == null) {
                return;
            }
            int pris = (range.getAmount() + 1) / 2;
            int reste = range.getAmount() - pris;
            poserObjet(slot, reste == 0 ? null : range.asQuantity(reste));
            joueur.setItemOnCursor(range.asQuantity(pris));
            return;
        }
        if (range == null || range.isSimilar(curseur)) {
            int deja = range == null ? 0 : range.getAmount();
            if (deja < curseur.getMaxStackSize()) {
                deplacer(slot, curseur, deja, 1);
            }
        } else {
            echanger(slot, curseur, range);
        }
    }

    private void deplacer(int slot, ItemStack curseur, int deja, int n) {
        poserObjet(slot, curseur.asQuantity(deja + n));
        int reste = curseur.getAmount() - n;
        joueur.setItemOnCursor(reste == 0 ? null : curseur.asQuantity(reste));
    }

    private void echanger(int slot, ItemStack curseur, ItemStack range) {
        if (curseur.getAmount() > curseur.getMaxStackSize()) {
            return;
        }
        poserObjet(slot, curseur);
        joueur.setItemOnCursor(range);
    }

    /** Shift + clic sur un objet déposé : il revient dans l'inventaire porté, dans la limite de la place libre. */
    private void reprendre(int slot) {
        ItemStack range = prendre(slot);
        if (range == null) {
            return;
        }
        Map<Integer, ItemStack> reste = joueur.getInventory().addItem(range);
        poserObjet(slot, reste.isEmpty() ? null : reste.values().iterator().next());
    }

    // ------------------------------------------------------------------ fermeture

    /** Ferme au tick suivant : un menu ne se ferme pas pendant un clic. */
    private void fermer(boolean vendre) {
        fermeture = true;
        choix = vendre;
        menus.plusTard(joueur, () -> {
            if (joueur.getOpenInventory().getTopInventory().getHolder(false) == this) {
                joueur.closeInventory();
            }
        });
    }

    void fermeture(InventoryCloseEvent.Reason raison) {
        menus.retirerCopies(joueur);
        boolean vendre;
        if (choix != null) {
            vendre = choix && raison != InventoryCloseEvent.Reason.DISCONNECT && raison != InventoryCloseEvent.Reason.DEATH;
        } else {
            vendre = raison == InventoryCloseEvent.Reason.PLAYER && plugin.reglages().depotVenteFermeture;
        }
        regler(vendre);
    }

    /** Arrêt du plugin : tout est rendu. */
    void rendreTout() {
        regler(false);
    }

    /** Mort du joueur menu ouvert : les objets déposés tombent avec les siens, ou restent dans son inventaire s'il est gardé. */
    void mort(PlayerDeathEvent e) {
        if (regle) {
            return;
        }
        regle = true;
        fermeture = true;
        List<ItemStack> sortis = sortirTout();
        if (sortis.isEmpty()) {
            return;
        }
        if (e.getKeepInventory()) {
            rendre(sortis);
        } else {
            // posés au sol ici : un objet ajouté à la liste de l'événement est lâché comme un jet du joueur, et là où jeter est
            // interdit (village de fête, île d'un autre) il disparaîtrait avec son inventaire
            for (ItemStack o : sortis) {
                joueur.getWorld().dropItemNaturally(joueur.getLocation(), o);
            }
        }
    }

    /** Sort tous les vrais objets du menu. */
    private List<ItemStack> sortirTout() {
        List<ItemStack> sortis = new ArrayList<>();
        for (int i = 0; i < objets.length; i++) {
            if (objets[i] != null) {
                sortis.add(objets[i]);
            }
            objets[i] = null;
            articles[i] = null;
        }
        inventaire.clear();
        return sortis;
    }

    /** Vend ou rend le contenu, une seule fois. */
    private void regler(boolean vendre) {
        if (regle) {
            return;
        }
        regle = true;
        fermeture = true;
        List<ItemStack> sortis = sortirTout();
        if (sortis.isEmpty()) {
            return;
        }
        if (!vendre || plugin.fermeture(joueur) != null) {
            rendre(sortis);
            return;
        }
        EtatPrix etat = plugin.prix().etat();
        Catalogue c = etat.catalogue;
        Panier panier = new Panier();
        List<ItemStack> invendus = new ArrayList<>();
        for (ItemStack o : sortis) {
            Article a = c.pourVente(o, joueur);
            if (a == null || plugin.ventes().protege(a, o) || plugin.prix().vente(etat, a, mods) <= 0) {
                invendus.add(o);
            } else {
                panier.ajouter(a, o, o.getAmount());
            }
        }
        Ventes.Bilan b;
        try {
            b = plugin.ventes().vendreHorsInventaire(joueur, etat, panier, "depot");
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Menu de dépôt de " + joueur.getName() + " : vente interrompue, objets rendus", e);
            rendre(sortis);
            plugin.textes().envoyer(joueur, "depot.erreur");
            return;
        }
        if (!b.ok()) {
            // rien n'a été payé : tout revient au joueur
            rendre(sortis);
            if (b.statut() != Ventes.Statut.RIEN) {
                plugin.textes().envoyer(joueur, b.statut() == Ventes.Statut.ECONOMIE_ABSENTE ? "commun.indisponible" : "depot.erreur");
            } else {
                plugin.textes().envoyer(joueur, "depot.rendu", "quantite", Montants.nombre(quantite(invendus)));
            }
            plugin.reglages().sonRefus.jouer(joueur);
            return;
        }
        rendre(invendus);
        plugin.textes().envoyer(joueur, "depot.vendu", "quantite", Montants.nombre(b.quantite()), "montant", Montants.nombre(b.net()),
                "prime", plugin.textePrime(b.prime()));
        if (b.bareme() != null) {
            plugin.annoncerBareme(joueur, plugin.reglages().bareme.tranche(b.bareme().avant() + b.brut()));
        }
        plugin.annoncerPlafond(joueur, b.plafondAtteint());
        if (!invendus.isEmpty()) {
            plugin.textes().envoyer(joueur, "depot.rendu", "quantite", Montants.nombre(quantite(invendus)));
        }
        plugin.reglages().sonVenteTout.jouer(joueur);
        // la vente a pu laisser au client un inventaire provisoire
        if (plugin.isEnabled()) {
            joueur.getScheduler().run(plugin, t -> joueur.updateInventory(), null);
        }
    }

    private static long quantite(List<ItemStack> l) {
        long n = 0;
        for (ItemStack o : l) {
            n += o.getAmount();
        }
        return n;
    }

    private void rendre(List<ItemStack> l) {
        if (!l.isEmpty()) {
            plugin.pages().donner(joueur, l.toArray(ItemStack[]::new));
        }
    }
}
