package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.boutique.Achats;
import org.Cry_Legende.sHShop.boutique.Economie;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.Rachats;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Menu de rachat (/rachat) : les ventes récentes du joueur, de la plus récente à la plus ancienne. Clic : racheter une pile ;
 * shift + clic : tout racheter. Un rachat coûte ce que la vente a rapporté, ou ce que l'objet rapporterait maintenant s'il
 * vaut plus (évènement, cours) : racheter puis revendre ne rapporte jamais rien. Chaque icône porte l'identifiant de son
 * entrée, relu au clic : la liste peut bouger entre l'affichage et le clic sans faire racheter un autre objet. Le staff peut
 * consulter le menu d'un joueur sans rien y racheter. Le bouton Retour lance une commande (/shop par défaut).
 */
final class MenuRachat extends MenuShop {

    static final int PAR_PAGE = 45;

    private final Menus menus;
    private final ConfigMenus.Rachat config;
    private final NamespacedKey cleEntree;
    private final UUID proprietaire;
    private final String nom;
    private final boolean consultation;
    private final int page;
    private final int pages;

    private MenuRachat(SHShop plugin, Menus menus, Player joueur, UUID proprietaire, String nom, boolean consultation, int page, int pages) {
        super(plugin, joueur);
        this.menus = menus;
        this.config = plugin.fichiers().menus().rachat;
        this.cleEntree = new NamespacedKey(plugin, "rachat");
        this.proprietaire = proprietaire;
        this.nom = nom;
        this.consultation = consultation;
        this.page = page;
        this.pages = pages;
        creer(6, (consultation ? config.titreAutre() : config.titre()).replace("{joueur}", nom).replace("{page}", String.valueOf(page + 1))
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
        int de = page * PAR_PAGE;
        int a = Math.min(l.size(), de + PAR_PAGE);
        List<Rachats.Vue> montrees = de < a ? l.subList(de, a) : List.of();
        long maintenant = System.currentTimeMillis();
        for (int i = 0; i < PAR_PAGE; i++) {
            inventaire.setItem(i, i < montrees.size() ? icone(montrees.get(i), maintenant) : null);
        }
        for (int i = PAR_PAGE; i < 54; i++) {
            inventaire.setItem(i, null);
        }
        if (page > 0 && config.precedent() != null) {
            poser(config.precedent(), objet(config.precedent().objet(), null, null, 0));
        }
        if (page < pages - 1 && config.suivant() != null) {
            poser(config.suivant(), objet(config.suivant().objet(), null, null, 0));
        }
        String minutes = String.valueOf(plugin.reglages().rachatMinutes);
        if (config.info() != null) {
            ItemStack info = (consultation ? config.infoAutre() : config.info().objet()).construire(t -> texte(t.replace("{minutes}", minutes)),
                    null, null, 0, plugin.getLogger());
            poser(config.info(), info);
        }
        if (caseRetour() >= 0) {
            poser(config.retour(), objet(config.retour().objet(), null, null, 0));
        }
    }

    /** Case du bouton Retour, ou -1 sans commande ou si un autre bouton occupe sa case. */
    private int caseRetour() {
        if (config.retour() == null || config.retour().commande() == null || config.retour().commande().isBlank()) {
            return -1;
        }
        int c = config.retour().premiere();
        if ((config.precedent() != null && c == config.precedent().premiere()) || (config.suivant() != null && c == config.suivant().premiere())
                || (config.info() != null && c == config.info().premiere())) {
            return -1;
        }
        return c;
    }

    /** Ce que {@code n} objets comme {@code modele} rapporteraient maintenant à ce joueur (0 s'ils ne se vendent plus). */
    private double valeurActuelle(ItemStack modele, long n) {
        MoteurPrix m = plugin.prix();
        EtatPrix etat = m.etat();
        Article a = etat.catalogue.pourVente(modele, joueur);
        if (a == null) {
            return 0;
        }
        double[] mods = m.modificateurs(joueur);
        double u = m.vente(etat, a, mods);
        // bonus d'évènement limité au plafond du joueur : ce que la revente lui rapporterait vraiment
        return u <= 0 ? 0 : plugin.bonus().vente(joueur.getUniqueId(), etat, a, mods, MoteurPrix.total(u, n), "menu", false).montant();
    }

    private ItemStack icone(Rachats.Vue v, long maintenant) {
        ItemStack icone = v.modele().clone();
        icone.setAmount((int) Math.min(v.pile(), 99));
        List<Component> lore = new ArrayList<>();
        ItemMeta meta = icone.getItemMeta();
        if (meta.hasLore() && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        String temps = duree(v.expire() - maintenant);
        double tout = consultation ? v.prix() : Rachats.cout(v.prix(), valeurActuelle(v.modele(), v.quantite()));
        double pile = consultation ? v.prixPile() : Rachats.cout(v.prixPile(), valeurActuelle(v.modele(), v.pile()));
        for (String l : consultation ? config.loreEntreeAutre() : config.loreEntree()) {
            lore.add(Textes.objet(Textes.remplacer(l, "quantite", Montants.nombre(v.quantite()), "montant", Montants.nombre(tout),
                    "pile", Montants.nombre(v.pile()), "prix-pile", Montants.nombre(pile), "temps", temps)));
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(cleEntree, PersistentDataType.STRING, v.id());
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

    /** Toutes les secondes (jamais pendant un clic) : comptes à rebours et contenu ; rouvert si le nombre de pages change. */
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
        if (slot == caseRetour()) {
            plugin.reglages().sonNavigation.jouer(joueur);
            String commande = config.retour().commande().strip();
            menus.plusTard(joueur, () -> joueur.performCommand(commande.startsWith("/") ? commande.substring(1) : commande));
        } else if (config.precedent() != null && slot == config.precedent().premiere() && page > 0) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirRachat(joueur, proprietaire, nom, consultation, page - 1));
        } else if (config.suivant() != null && slot == config.suivant().premiere() && page < pages - 1) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirRachat(joueur, proprietaire, nom, consultation, page + 1));
        } else if (slot < PAR_PAGE && !consultation && joueur.getUniqueId().equals(proprietaire)) {
            ItemStack o = inventaire.getItem(slot);
            String id = o == null || o.isEmpty() ? null : o.getPersistentDataContainer().get(cleEntree, PersistentDataType.STRING);
            if (id != null) {
                racheter(id, o.getType().getMaxStackSize(), type.isShiftClick());
            }
        }
    }

    /**
     * Rachat : la place d'abord, puis le lot est retiré de l'entrée (un double clic ne trouve plus rien), puis payé au plus
     * haut de ce qu'il a rapporté et de ce qu'il rapporterait maintenant ; un paiement refusé remet le lot. Les objets ne
     * sont donnés qu'une fois payés.
     */
    private void racheter(String id, int taillePile, boolean tout) {
        Rachats.Vue v = null;
        for (Rachats.Vue x : plugin.rachats().liste(proprietaire)) {
            if (x.id().equals(id)) {
                v = x;
                break;
            }
        }
        if (v == null) {
            menus.plusTard(joueur, this::rafraichir);
            return;
        }
        long voulu = tout ? v.quantite() : Math.min(v.quantite(), Math.max(1, taillePile));
        // inventaire porté d'un autre plugin (arène, parcours) : les objets disparaîtraient quand il le remettrait
        if (!plugin.pages().pagesOuvertes(joueur) || plugin.fermeture(joueur) != null) {
            refus("rachat.indisponible-ici");
            return;
        }
        Economie eco = plugin.economie();
        if (!eco.prete()) {
            refus("commun.indisponible");
            return;
        }
        if (plugin.achats().place(joueur, v.modele()) < voulu) {
            refus("rachat.pas-de-place", "quantite", Montants.nombre(voulu));
            return;
        }
        Rachats.Pris pris = plugin.rachats().prendre(joueur.getUniqueId(), id, voulu);
        if (pris == null) {
            menus.plusTard(joueur, this::rafraichir);
            return;
        }
        double cout = Rachats.cout(pris.recu(), valeurActuelle(pris.modele(), pris.quantite()));
        double avant = eco.solde(joueur);
        boolean assez;
        boolean preleve;
        try {
            assez = eco.a(joueur, cout);
            preleve = assez && eco.prelever(joueur, cout);
        } catch (RuntimeException e) {
            // l'économie a levé : le solde dit si l'argent est parti
            plugin.getLogger().log(Level.SEVERE, "Paiement du rachat de " + joueur.getName() + " en erreur", e);
            assez = true;
            preleve = eco.solde(joueur) <= avant - cout + 0.005;
        }
        if (!assez) {
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            refus("rachat.pas-assez-argent", "montant", Montants.nombre(cout));
            return;
        }
        if (!preleve) {
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            refus("rachat.erreur");
            return;
        }
        try {
            plugin.pages().donner(joueur, Achats.piles(pris.modele(), (int) pris.quantite()));
        } catch (RuntimeException | LinkageError e) {
            // rien n'a pu être donné : argent rendu et lot remis
            eco.verser(joueur, cout);
            plugin.rachats().rendre(joueur.getUniqueId(), pris);
            plugin.getLogger().log(Level.SEVERE, "Rachat de " + joueur.getName() + " non livré, remboursé", e);
            refus("rachat.erreur");
            return;
        }
        plugin.achats().noter(joueur, plugin.prix().etat().catalogue.pourVente(pris.modele(), null), pris.modele(), (int) pris.quantite(),
                cout, "rachat", Journal.Type.RACHAT);
        plugin.reglages().sonRachat.jouer(joueur);
        plugin.textes().envoyer(joueur, "rachat.fait", "quantite", Montants.nombre(pris.quantite()),
                "objet", plugin.noms().francais(pris.modele().getType()), "montant", Montants.nombre(cout));
        menus.plusTard(joueur, this::rafraichir);
    }

    private void refus(String cle, String... remplacements) {
        plugin.textes().envoyer(joueur, cle, remplacements);
        plugin.reglages().sonRefus.jouer(joueur);
    }
}
