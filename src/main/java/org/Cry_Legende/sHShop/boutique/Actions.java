package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.Reglages;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Les gestes du joueur (menus et /vendre), avec leurs messages et leurs sons. Toujours sur le fil du joueur ; la boutique
 * fermée (mode de jeu, monde) refuse tout.
 */
public final class Actions {

    private final SHShop plugin;
    private final Map<UUID, Integer> dernierPages = new ConcurrentHashMap<>();

    public Actions(SHShop plugin) {
        this.plugin = plugin;
    }

    /** Nom affiché d'un article : son nom dans le fichier, sinon le nom français de l'objet. */
    public String nom(Article a) {
        return a.objet.nom != null ? a.objet.nom : plugin.noms().francais(a.materiau);
    }

    /** Vrai si la boutique est ouverte à ce joueur ici ; sinon le message est envoyé. */
    public boolean ouverte(Player p) {
        String cle = plugin.fermeture(p);
        if (cle == null) {
            return true;
        }
        plugin.textes().envoyer(p, cle);
        plugin.reglages().sonRefus.jouer(p);
        return false;
    }

    private void refus(Player p, String cle, String... remplacements) {
        plugin.textes().envoyer(p, cle, remplacements);
        plugin.reglages().sonRefus.jouer(p);
    }

    /** Achat depuis un menu ; vrai s'il est fait. */
    public boolean acheter(Player p, Article a, int quantite, String canal) {
        if (!ouverte(p)) {
            return false;
        }
        if (!a.autorise(p)) {
            refus(p, "boutique.article-refuse");
            return false;
        }
        Achats.Resultat r = plugin.achats().acheter(p, plugin.prix().etat(), a, quantite, canal);
        String q = Montants.nombre(r.quantite());
        String m = Montants.nombre(r.montant());
        switch (r.statut()) {
            case OK -> {
                plugin.textes().envoyer(p, "achat.fait", "quantite", q, "objet", nom(a), "montant", m);
                plugin.reglages().sonAchat.jouer(p);
                return true;
            }
            case PAS_ARGENT -> refus(p, "achat.pas-assez-argent", "quantite", q, "objet", nom(a), "montant", m);
            case PAS_DE_PLACE -> refus(p, "achat.pas-de-place", "quantite", q, "objet", nom(a));
            case IMPOSSIBLE -> refus(p, "achat.impossible");
            case ECONOMIE_ABSENTE -> refus(p, "commun.indisponible");
            default -> refus(p, "achat.erreur");
        }
        return false;
    }

    /** Vend {@code n} objets d'un article pris dans l'inventaire (menu de quantité, quantité précise) ; vrai si fait. */
    public boolean vendreQuantite(Player p, Article a, int n, String canal) {
        if (!ouverte(p)) {
            return false;
        }
        if (!a.vendable()) {
            refus(p, "vente.impossible");
            return false;
        }
        EtatPrix etat = plugin.prix().etat();
        Panier panier = plugin.ventes().lireInventaire(p, etat, a, n, false);
        if (panier.quantite() < n) {
            refus(p, "vente.pas-assez", "quantite", Montants.nombre(n), "objet", nom(a));
            return false;
        }
        return conclure(p, plugin.ventes().vendreInventaire(p, etat, panier, canal), "vente.fait", nom(a), false);
    }

    /** Vend tout ce que le joueur a de cet article ; {@code cle} : message de réussite. */
    public boolean vendreArticle(Player p, Article a, String canal, String cle) {
        if (!ouverte(p)) {
            return false;
        }
        if (!a.vendable()) {
            refus(p, "vente.impossible");
            return false;
        }
        EtatPrix etat = plugin.prix().etat();
        Panier panier = plugin.ventes().lireInventaire(p, etat, a, -1, false);
        if (panier.vide()) {
            refus(p, "vente.pas-assez", "quantite", "1", "objet", nom(a));
            return false;
        }
        return conclure(p, plugin.ventes().vendreInventaire(p, etat, panier, canal), cle, nom(a), true);
    }

    /** /vendre tout : un passage sur l'inventaire, un paiement, un message. */
    public void vendreTout(Player p) {
        if (!ouverte(p)) {
            return;
        }
        long t0 = System.nanoTime();
        EtatPrix etat = plugin.prix().etat();
        Ventes ventes = plugin.ventes();
        Panier panier = ventes.lireInventaire(p, etat, null, -1, false);
        if (panier.vide()) {
            refus(p, "vente.rien");
            return;
        }
        Ventes.Bilan b = ventes.vendreInventaire(p, etat, panier, "vendre");
        long duree = System.nanoTime() - t0;
        if (b.ok()) {
            ventes.mesurer(duree, b.nanosArgent());
        }
        conclure(p, b, "vente.tout", null, true);
    }

    /** /vendre main [quantité] : l'objet en main (toute la pile, ou la quantité donnée). */
    public void vendreMain(Player p, String quantite) {
        if (!ouverte(p)) {
            return;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        if (main.isEmpty()) {
            refus(p, "vente.main-vide");
            return;
        }
        int max = main.getAmount();
        int n = max;
        if (quantite != null) {
            n = Montants.quantite(quantite, max);
            if (n <= 0) {
                refus(p, "vente.main-quantite", "max", String.valueOf(max));
                return;
            }
        }
        EtatPrix etat = plugin.prix().etat();
        Article a = etat.catalogue.pourVente(main, p);
        if (a == null || plugin.ventes().protege(a, main) || plugin.prix().vente(etat, a, plugin.prix().modificateurs(p)) <= 0) {
            refus(p, "vente.main-invendable");
            return;
        }
        Panier panier = new Panier();
        panier.noterCase(p.getInventory().getHeldItemSlot(), main, n, panier.ajouter(a, main, n));
        conclure(p, plugin.ventes().vendreInventaire(p, etat, panier, "vendre"), "vente.fait", nom(a), false);
    }

    /** /vendre maintout : tous les objets du même article que celui en main. */
    public void vendreMainTout(Player p) {
        if (!ouverte(p)) {
            return;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        if (main.isEmpty()) {
            refus(p, "vente.main-vide");
            return;
        }
        Article a = plugin.prix().etat().catalogue.pourVente(main, p);
        if (a == null || plugin.ventes().protege(a, main)) {
            refus(p, "vente.main-invendable");
            return;
        }
        vendreArticle(p, a, "vendre", "vente.main-tout");
    }

    /**
     * /vendre pages : chaque autre page (posée par SHInventoryPages), puis l'inventaire porté ; un seul message et une seule
     * vente dans %shshop_ventes%.
     */
    public void vendrePages(Player p) {
        if (!ouverte(p)) {
            return;
        }
        Reglages r = plugin.reglages();
        int maintenant = org.bukkit.Bukkit.getCurrentTick();
        Integer avant = dernierPages.get(p.getUniqueId());
        if (avant != null && maintenant - avant < r.pagesAttenteTicks && maintenant >= avant) {
            refus(p, "vente.pages-attente");
            return;
        }
        dernierPages.put(p.getUniqueId(), maintenant);
        long[] quantite = {0};
        double[] montant = {0, 0};
        Bareme.Tranche[] tranche = {null};
        Evenements.EvenementPrix[] plafond = {null};
        boolean[] erreur = {false};
        Ventes ventes = plugin.ventes();
        int pages = 0;
        try {
            // pages d'abord : la copie gardée par SHInventoryPages juste avant contient aussi l'inventaire porté intact
            pages = plugin.pages().appliquerAuxPages(p, "vendre_pages", page -> {
                EtatPrix etat = plugin.prix().etat();
                Ventes.Bilan b = ventes.vendreInventaire(p, etat, ventes.lireInventaire(p, etat, null, -1, true), "vendre", false);
                cumuler(b, quantite, montant, tranche, erreur, plafond);
            });
            EtatPrix etat = plugin.prix().etat();
            cumuler(ventes.vendreInventaire(p, etat, ventes.lireInventaire(p, etat, null, -1, false), "vendre", false),
                    quantite, montant, tranche, erreur, plafond);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.SEVERE, "/vendre pages de " + p.getName() + " interrompu", e);
            erreur[0] = true;
        }
        if (erreur[0]) {
            plugin.textes().envoyer(p, "vente.erreur");
        }
        if (quantite[0] == 0) {
            if (!erreur[0]) {
                refus(p, "vente.pages-rien");
            }
            return;
        }
        plugin.compteur().ajouter(p.getUniqueId(), 1);
        plugin.textes().envoyer(p, "vente.pages", "quantite", Montants.nombre(quantite[0]), "pages", String.valueOf(pages + 1),
                "montant", Montants.nombre(montant[0]), "prime", plugin.textePrime(montant[1]));
        plugin.annoncerBareme(p, tranche[0]);
        plugin.annoncerPlafond(p, plafond[0]);
        r.sonVenteTout.jouer(p);
    }

    private void cumuler(Ventes.Bilan b, long[] quantite, double[] montant, Bareme.Tranche[] tranche, boolean[] erreur,
                         Evenements.EvenementPrix[] plafond) {
        if (b.ok()) {
            quantite[0] += b.quantite();
            montant[0] += b.net();
            montant[1] += b.prime();
            if (b.plafondAtteint() != null) {
                plafond[0] = b.plafondAtteint();
            }
            if (b.bareme() != null) {
                tranche[0] = plugin.reglages().bareme.tranche(b.bareme().avant() + b.brut());
            }
        } else if (b.statut() != Ventes.Statut.RIEN) {
            erreur[0] = true;
        }
    }

    public void oublier(UUID joueur) {
        dernierPages.remove(joueur);
    }

    /** Message et son d'une vente faite (ou refusée par l'économie). */
    private boolean conclure(Player p, Ventes.Bilan b, String cle, String objet, boolean tout) {
        Textes t = plugin.textes();
        Reglages r = plugin.reglages();
        switch (b.statut()) {
            case OK -> {
                String prime = plugin.textePrime(b.prime());
                if (objet == null) {
                    t.envoyer(p, cle, "quantite", Montants.nombre(b.quantite()), "montant", Montants.nombre(b.net()), "prime", prime);
                } else {
                    t.envoyer(p, cle, "quantite", Montants.nombre(b.quantite()), "objet", objet, "montant", Montants.nombre(b.net()),
                            "prime", prime);
                }
                if (b.bareme() != null) {
                    plugin.annoncerBareme(p, r.bareme.tranche(b.bareme().avant() + b.brut()));
                }
                plugin.annoncerPlafond(p, b.plafondAtteint());
                (tout ? r.sonVenteTout : r.sonVente).jouer(p);
                return true;
            }
            case RIEN -> refus(p, "vente.rien");
            case ECONOMIE_ABSENTE -> refus(p, "commun.indisponible");
            default -> refus(p, "vente.erreur");
        }
        return false;
    }
}
