package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.Reglages;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.api.SHShopVenteEvent;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.TotauxJour;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.List;
import java.util.UUID;

/**
 * Toutes les ventes de la boutique passent ici : lecture de l'inventaire en un passage (regroupement par article), prix,
 * barème, retrait des objets, UN paiement, puis compteur, classement, rachat, journal et évènements. Les objets sont
 * retirés avant le paiement et remis si l'économie le refuse : jamais d'objet perdu ni d'argent sans objet.
 * À appeler sur le fil du joueur.
 */
public final class Ventes {

    public enum Statut { OK, RIEN, PAIEMENT_REFUSE, ECONOMIE_ABSENTE }

    /**
     * Résultat d'une vente : objets vendus, montant touché, brut, le barème s'il a retenu quelque chose, le bonus des
     * évènements de prix compris dans le brut, et l'évènement dont la vente a atteint le plafond (null sinon).
     */
    public record Bilan(Statut statut, long quantite, double net, double brut, TotauxJour.Application bareme, List<Panier.Groupe> groupes,
                        long nanosArgent, double prime, Evenements.EvenementPrix plafondAtteint) {
        public boolean ok() {
            return statut == Statut.OK;
        }

        static Bilan echec(Statut s) {
            return new Bilan(s, 0, 0, 0, null, List.of(), 0, 0, null);
        }
    }

    // coût des 64 derniers /vendre tout (lecture + vente, paiement compris) et de leur paiement, en nanosecondes
    private final long[] couts = new long[64];
    private final long[] coutsArgent = new long[64];
    private long nombreCouts;

    private final SHShop plugin;

    public Ventes(SHShop plugin) {
        this.plugin = plugin;
    }

    /**
     * Lit l'inventaire porté en un passage. {@code seul} : seulement cet article (null : tous) ; {@code limite} : quantité
     * au plus (-1 : tout) ; {@code stockage} : seulement les 36 cases de rangement (une page posée par SHInventoryPages),
     * sinon armure et main secondaire selon config.yml.
     */
    public Panier lireInventaire(Player p, EtatPrix etat, Article seul, long limite, boolean stockage) {
        Reglages r = plugin.reglages();
        Catalogue c = etat.catalogue;
        MoteurPrix moteur = plugin.prix();
        double[] mods = moteur.modificateurs(p);
        PlayerInventory inv = p.getInventory();
        ItemStack[] contenu = inv.getContents();
        Panier panier = new Panier();
        long reste = limite < 0 ? Long.MAX_VALUE : limite;
        int fin = Math.min(contenu.length, stockage ? 36 : 41);
        for (int i = 0; i < fin && reste > 0; i++) {
            if (i >= 36 && ((i <= 39 && r.exclureArmure) || (i == 40 && r.exclureMainSecondaire))) {
                continue;
            }
            ItemStack objet = contenu[i];
            if (objet == null || objet.isEmpty()) {
                continue;
            }
            Article a = c.pourVente(objet, p);
            if (a == null || (seul != null && a != seul) || protege(a, objet) || moteur.vente(etat, a, mods) <= 0) {
                continue;
            }
            int n = (int) Math.min(objet.getAmount(), reste);
            panier.noterCase(i, objet, n, panier.ajouter(a, objet, n));
            reste -= n;
        }
        return panier;
    }

    /** Note le coût d'un /vendre tout (total et part du paiement, en ns). */
    public synchronized void mesurer(long total, long argent) {
        int i = (int) (nombreCouts++ % couts.length);
        couts[i] = total;
        coutsArgent[i] = argent;
    }

    /** {médiane du total, médiane du paiement, nombre de mesures} des 64 derniers /vendre tout, en ns ; null sans mesure. */
    public synchronized long[] medianes() {
        int n = (int) Math.min(nombreCouts, couts.length);
        if (n == 0) {
            return null;
        }
        long[] t = java.util.Arrays.copyOf(couts, n);
        long[] a = java.util.Arrays.copyOf(coutsArgent, n);
        java.util.Arrays.sort(t);
        java.util.Arrays.sort(a);
        return new long[]{t[n / 2], a[n / 2], nombreCouts};
    }

    /** Un objet reconnu par son seul matériau mais marqué par un plugin (sélecteur de pages...) ne se vend jamais. */
    public boolean protege(Article a, ItemStack objet) {
        if (a.comparer != Article.Comparaison.MATERIAU) {
            return false;
        }
        List<NamespacedKey> cles = plugin.clesProtegees();
        if (cles.isEmpty() || !objet.hasItemMeta()) {
            return false;
        }
        var pdc = objet.getPersistentDataContainer();
        for (NamespacedKey k : cles) {
            if (pdc.has(k)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vend ce qui a été lu dans l'inventaire : les cases sont vidées avant le paiement, remises s'il échoue. Les objets lus
     * sont des vues directes sur les cases : les réduire vide la case sans paquet par case (le client est mis à jour en une
     * fois à la fin du tick, comme quand le jeu consomme un objet). Tout se passe dans le même tick, sur le fil du joueur.
     * La vente payée compte pour une dans %shshop_ventes%.
     */
    public Bilan vendreInventaire(Player p, EtatPrix etat, Panier panier, String canal) {
        return vendreInventaire(p, etat, panier, canal, true);
    }

    /**
     * Comme {@link #vendreInventaire(Player, EtatPrix, Panier, String)} ; {@code compter} faux : la vente ne compte pas dans
     * %shshop_ventes%, l'appelant compte lui-même une seule vente pour toute son opération (/vendre pages).
     */
    public Bilan vendreInventaire(Player p, EtatPrix etat, Panier panier, String canal, boolean compter) {
        PlayerInventory inv = p.getInventory();
        return vendre(p, etat, panier, canal, compter, () -> {
            for (int k = 0; k < panier.nbCases; k++) {
                int reste = panier.quantites[k] - panier.pris[k];
                panier.originaux[k].setAmount(reste);
                // la case doit refléter le retrait ; sinon (vue qui n'était pas directe), elle est posée à la main
                ItemStack apres = inv.getItem(panier.cases[k]);
                int vu = apres == null || apres.isEmpty() ? 0 : apres.getAmount();
                if (vu != reste) {
                    inv.setItem(panier.cases[k], reste <= 0 ? null : panier.modeles[k].asQuantity(reste));
                }
            }
        }, () -> {
            for (int k = 0; k < panier.nbCases; k++) {
                inv.setItem(panier.cases[k], panier.modeles[k].asQuantity(panier.quantites[k]));
            }
        });
    }

    /**
     * Vend des objets déjà sortis de l'inventaire (menu de dépôt) : rien à retirer. Statut autre que OK : rien n'est payé et
     * l'appelant garde ses objets.
     */
    public Bilan vendreHorsInventaire(Player p, EtatPrix etat, Panier panier, String canal) {
        return vendre(p, etat, panier, canal, true, () -> {
        }, () -> {
        });
    }

    private Bilan vendre(Player p, EtatPrix etat, Panier panier, String canal, boolean compter, Runnable retirer,
                         Runnable remettre) {
        if (panier.vide()) {
            return Bilan.echec(Statut.RIEN);
        }
        Economie eco = plugin.economie();
        if (!eco.prete()) {
            return Bilan.echec(Statut.ECONOMIE_ABSENTE);
        }
        MoteurPrix moteur = plugin.prix();
        double[] mods = moteur.modificateurs(p);
        double brut = 0;
        long quantite = 0;
        for (Panier.Groupe g : panier.groupes) {
            g.unite = moteur.vente(etat, g.article, mods);
            if (g.unite <= 0) {
                // un article qui ne rapporte rien ne se vend pas : rien n'est retiré
                return Bilan.echec(Statut.RIEN);
            }
            g.brut = MoteurPrix.total(g.unite, g.quantite);
        }
        UUID uuid = p.getUniqueId();
        // bonus des évènements de prix : retiré sur un canal sans bonus, limité au plafond du joueur (pris d'un coup)
        Bonus bonus = plugin.bonus();
        List<Bonus.Ajuste> primes = new java.util.ArrayList<>(panier.groupes.size());
        Evenements.EvenementPrix plafond = null;
        for (Panier.Groupe g : panier.groupes) {
            Bonus.Ajuste aj = bonus.vente(uuid, etat, g.article, mods, g.brut, canal, true);
            primes.add(aj);
            g.brut = aj.montant();
            if (aj.plafondAtteint()) {
                plafond = aj.evenement();
            }
            brut += g.brut;
            quantite += g.quantite;
        }
        brut = MoteurPrix.arrondir(brut);
        Bareme bareme = plugin.reglages().bareme;
        TotauxJour.Application app = plugin.totaux().appliquer(uuid, brut, bareme);
        double net = app.net();
        repartir(panier, brut, net);
        try {
            retirer.run();
        } catch (RuntimeException e) {
            remettre.run();
            plugin.totaux().annuler(uuid, brut, net);
            primes.forEach(aj -> bonus.annuler(uuid, aj));
            throw e;
        }
        double avant = eco.solde(p);
        long t0 = System.nanoTime();
        boolean paye;
        try {
            paye = eco.verser(p, net);
        } catch (RuntimeException e) {
            // l'économie a levé : le solde dit si l'argent est arrivé
            paye = eco.solde(p) >= avant + net - 0.005;
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Paiement de la vente de " + p.getName() + " en erreur ("
                    + (paye ? "versé quand même" : "non versé") + ")", e);
        }
        long argent = System.nanoTime() - t0;
        if (!paye) {
            remettre.run();
            plugin.totaux().annuler(uuid, brut, net);
            primes.forEach(aj -> bonus.annuler(uuid, aj));
            plugin.getLogger().warning("Vente de " + p.getName() + " refusée par l'économie (" + Montants.nombre(net) + ") : objets rendus");
            return Bilan.echec(Statut.PAIEMENT_REFUSE);
        }
        // vente payée. Le barème a gardé une part de la vente : le bonus n'est pris sur le plafond que pour ce que le joueur
        // touche, le reste lui est rendu
        double prime = bonus.apresBareme(uuid, primes, brut > 0 ? net / brut : 1);
        try {
            noter(p, panier, canal, compter);
        } catch (RuntimeException e) {
            // payé et retiré : la vente est faite, seul son suivi a échoué
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Suivi de la vente de " + p.getName() + " en erreur", e);
        }
        return new Bilan(Statut.OK, quantite, net, brut, net < brut - 0.004 ? app : null, panier.groupes, argent, prime, plafond);
    }

    /** Répartit le montant touché entre groupes et lots, au prorata du brut (le dernier prend le reste). */
    private static void repartir(Panier panier, double brut, double net) {
        double reste = net;
        List<Panier.Groupe> gs = panier.groupes;
        for (int i = 0; i < gs.size(); i++) {
            Panier.Groupe g = gs.get(i);
            g.net = i == gs.size() - 1 ? MoteurPrix.arrondir(reste) : brut <= 0 ? 0 : MoteurPrix.arrondir(g.brut * net / brut);
            reste -= g.net;
            double resteLot = g.net;
            for (int j = 0; j < g.lots.size(); j++) {
                Panier.Lot l = g.lots.get(j);
                l.net = j == g.lots.size() - 1 ? MoteurPrix.arrondir(resteLot) : MoteurPrix.arrondir(g.net * l.quantite / g.quantite);
                resteLot -= l.net;
            }
        }
    }

    /**
     * Compteur, classement, rachat, journal et évènements d'une vente payée. Le compteur (%shshop_ventes%) prend une vente par
     * opération payée, quel que soit le nombre d'objets différents vendus.
     */
    private void noter(Player p, Panier panier, String canal, boolean compter) {
        Reglages r = plugin.reglages();
        UUID uuid = p.getUniqueId();
        long maintenant = System.currentTimeMillis();
        long jour = plugin.totaux().aujourdhui();
        boolean classement = r.classementCanaux.contains(canal);
        boolean rachat = r.rachatCanaux.contains(canal);
        boolean evenement = SHShopVenteEvent.getHandlerList().getRegisteredListeners().length > 0;
        boolean payee = false;
        double touche = 0;
        for (Panier.Groupe g : panier.groupes) {
            Article a = g.article;
            if (g.net > 0) {
                payee = true;
                touche += g.net;
            }
            if (classement) {
                plugin.classement().ajouter(a.cle, a.materiau, g.quantite, g.net);
            }
            for (Panier.Lot l : g.lots) {
                if (rachat) {
                    plugin.rachats().ajouter(uuid, l.modele, l.quantite, l.net);
                }
                if (evenement) {
                    Bukkit.getPluginManager().callEvent(new SHShopVenteEvent(p, a.cle, l.modele.asOne(), l.quantite, l.net, canal));
                }
            }
            plugin.journal().noter(new Journal.Mouvement(maintenant, jour, uuid, p.getName(), Journal.Type.VENTE, canal, a.cle,
                    a.materiau.name(), (int) Math.min(Integer.MAX_VALUE, g.quantite), g.net, g.brut, true));
        }
        if (compter && payee) {
            plugin.compteur().ajouter(uuid, 1);
        }
        if (touche > 0 && r.compteurMontantCanaux.contains(canal)) {
            plugin.compteur().ajouterMontant(uuid, touche);
        }
    }
}
