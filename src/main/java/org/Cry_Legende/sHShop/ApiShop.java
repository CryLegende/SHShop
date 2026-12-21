package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.api.SHShopAPI;
import org.Cry_Legende.sHShop.boutique.Bonus;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.TotauxJour;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** L'API publique : prix d'un objet et ventes déclarées par d'autres plugins. Rien n'y bloque ni n'attend la base. */
final class ApiShop implements SHShopAPI {

    // coût d'un prix (une demande sur 64 est mesurée)
    final LongAdder prixNombre = new LongAdder();
    final LongAdder prixNanos = new LongAdder();
    private final AtomicLong demandes = new AtomicLong();
    private final SHShop plugin;
    private volatile boolean arrete;
    private volatile long derniereAlerte;

    ApiShop(SHShop plugin) {
        this.plugin = plugin;
    }

    @Override
    public double prixVente(OfflinePlayer joueur, ItemStack objet) {
        boolean mesure = (demandes.incrementAndGet() & 63) == 0;
        long t0 = mesure ? System.nanoTime() : 0;
        double v = prix(joueur, objet, true);
        if (mesure) {
            prixNanos.add(System.nanoTime() - t0);
            prixNombre.increment();
        }
        return v;
    }

    @Override
    public double prixAchat(OfflinePlayer joueur, ItemStack objet) {
        return prix(joueur, objet, false);
    }

    private double prix(OfflinePlayer joueur, ItemStack objet, boolean vente) {
        if (objet == null || objet.isEmpty()) {
            return -1;
        }
        Player p = joueur == null ? null : joueur.getPlayer();
        MoteurPrix m = plugin.prix();
        EtatPrix e = m.etat();
        Article a = vente ? e.catalogue.pourVente(objet, p) : e.catalogue.pourAchat(objet, p);
        if (a == null) {
            return -1;
        }
        double[] mods = m.modificateurs(p);
        return vente ? m.vente(e, a, mods) : m.achat(e, a, mods);
    }

    /** L'arrêt du plugin : une instance gardée par un autre plugin ne compte plus rien (et le dit). */
    void arreter() {
        arrete = true;
    }

    private boolean arreteSignale(String quoi) {
        if (!arrete) {
            return false;
        }
        long maintenant = System.currentTimeMillis();
        if (maintenant - derniereAlerte > 60_000) {
            derniereAlerte = maintenant;
            plugin.getLogger().warning("SHShop est arrêté : " + quoi + " non comptée (relire SHShopAPI.get() après un rechargement).");
        }
        return true;
    }

    private static String canal(String canal) {
        String c = canal == null || canal.isBlank() ? "autre" : canal.strip().toLowerCase(Locale.ROOT);
        return c.length() > 16 ? c.substring(0, 16) : c;
    }

    private String cle(ItemStack objet) {
        Article a = plugin.prix().etat().catalogue.pourVente(objet, null);
        return a != null ? a.cle : "?:" + objet.getType().name().toLowerCase(Locale.ROOT);
    }

    /** Une vente déclarée : brut compté après bonus, bonus pris sur le plafond (et sa période), pour l'annuler à l'identique. */
    private record Declaree(double brut, double prime, String periode, long quand) {
    }

    // ventes déclarées des 10 dernières minutes, par joueur, objet, quantité, montant et canal : annulerVente défait
    // exactement ce que declarerVente a fait (brut et plafond)
    private final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ConcurrentLinkedDeque<Declaree>> declarees =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final long GARDE_DECLAREES = 600_000L;

    private static String cleDeclaree(UUID uuid, ItemStack objet, int quantite, double montantBrut, String canal) {
        return uuid + "|" + objet.getType() + "|" + quantite + "|" + Math.round(montantBrut * 100) + "|" + canal;
    }

    private void noterDeclaree(String cle, Declaree d) {
        long maintenant = d.quand();
        if (declarees.size() > 2000) {
            declarees.values().forEach(q -> q.removeIf(x -> maintenant - x.quand() > GARDE_DECLAREES));
            declarees.values().removeIf(java.util.Collection::isEmpty);
        }
        declarees.computeIfAbsent(cle, k -> new java.util.concurrent.ConcurrentLinkedDeque<>()).addLast(d);
    }

    private Declaree reprendreDeclaree(String cle) {
        java.util.concurrent.ConcurrentLinkedDeque<Declaree> q = declarees.get(cle);
        if (q == null) {
            return null;
        }
        long maintenant = System.currentTimeMillis();
        Declaree d;
        while ((d = q.pollLast()) != null) {
            if (maintenant - d.quand() <= GARDE_DECLAREES) {
                return d;
            }
        }
        declarees.remove(cle, q);
        return null;
    }

    /** L'article d'un objet vendu par un autre plugin : celui du joueur s'il est là (comme ses prix), sinon sans droits. */
    private static Article article(EtatPrix etat, ItemStack objet, Player enLigne) {
        Article a = enLigne == null ? null : etat.catalogue.pourVente(objet, enLigne);
        return a != null ? a : etat.catalogue.pourVente(objet, null);
    }

    @Override
    public double declarerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, String canal) {
        if (joueur == null || objet == null || quantite <= 0 || !(montantBrut > 0) || !Double.isFinite(montantBrut)) {
            return montantBrut > 0 && Double.isFinite(montantBrut) ? montantBrut : 0;
        }
        if (arreteSignale("une vente déclarée")) {
            return montantBrut;
        }
        UUID uuid = joueur.getUniqueId();
        // bonus des évènements de prix : le montant déclaré est au prix avec évènement (prixVente) ; retiré sur un canal
        // sans bonus (vente automatique des coffres), limité au plafond du joueur
        String c = canal(canal);
        Player enLigne = joueur.getPlayer();
        EtatPrix etat = plugin.prix().etat();
        Article article = article(etat, objet, enLigne);
        double brut = MoteurPrix.arrondir(montantBrut);
        boolean change = false;
        Bonus.Ajuste aj = null;
        if (article != null) {
            aj = plugin.bonus().vente(uuid, etat, article, plugin.prix().modificateurs(enLigne), brut, c, true);
            change = Math.abs(aj.montant() - brut) > 0.004;
            brut = aj.montant();
        }
        double pris = aj == null ? 0 : aj.prime();
        try {
            Reglages r = plugin.reglages();
            Bareme b = r.bareme;
            TotauxJour.Application app = plugin.totaux().appliquer(uuid, brut, b);
            // le barème garde une part de la vente : le bonus n'est pris sur le plafond que pour ce que le joueur touche
            double prime = aj == null ? 0 : plugin.bonus().apresBareme(uuid, java.util.List.of(aj), brut > 0 ? app.net() / brut : 1);
            pris = prime;
            noterDeclaree(cleDeclaree(uuid, objet, quantite, montantBrut, c),
                    new Declaree(brut, prime, aj == null ? null : aj.periode(), System.currentTimeMillis()));
            String cle = article != null ? article.cle : cle(objet);
            String nom = NomsJoueurs.nom(joueur);
            plugin.journal().noter(new Journal.Mouvement(System.currentTimeMillis(), plugin.totaux().aujourdhui(), uuid, nom,
                    Journal.Type.VENTE, c, cle, objet.getType().name(), quantite, app.net(), brut, false));
            if (r.classementCanaux.contains(c)) {
                plugin.classement().ajouter(cle, objet.getType(), quantite, app.net());
            }
            if (r.compteurMontantCanaux.contains(c)) {
                plugin.compteur().ajouterMontant(uuid, app.net());
            }
            // le barème n'est jamais silencieux : le joueur est prévenu quand une vente lui fait franchir un seuil
            Bareme.Tranche avant = b.tranche(app.avant());
            Bareme.Tranche apres = b.tranche(app.avant() + brut);
            if (apres != null && apres != avant && enLigne != null) {
                plugin.annoncerBareme(enLigne, apres);
            }
            if (aj != null && aj.plafondAtteint() && enLigne != null) {
                plugin.annoncerPlafond(enLigne, aj.evenement());
            }
            // barème coupé (ou sans retenue) et sans bonus retenu : exactement le montant donné, sans arrondi
            return b.actif() && app.net() < brut - 0.004 ? app.net() : change ? brut : montantBrut;
        } catch (RuntimeException ex) {
            // la vente n'est pas comptée : le plafond encore pris revient au joueur
            if (aj != null && pris > 0) {
                plugin.primes().rendre(aj.periode(), uuid, pris);
            }
            throw ex;
        }
    }

    @Override
    public boolean estUnBaton(ItemStack objet) {
        return plugin.batons() != null && plugin.batons().objets().lire(objet) != null;
    }

    @Override
    public void annulerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, double montantVerse, String canal) {
        if (joueur == null || objet == null || quantite <= 0 || !Double.isFinite(montantBrut) || !Double.isFinite(montantVerse)
                || arreteSignale("une annulation de vente")) {
            return;
        }
        double brut = MoteurPrix.arrondir(Math.max(0, montantBrut));
        double verse = MoteurPrix.arrondir(Math.max(0, montantVerse));
        UUID uuid = joueur.getUniqueId();
        String canalVente = canal(canal);
        Player enLigne = joueur.getPlayer();
        EtatPrix etat = plugin.prix().etat();
        Article article = article(etat, objet, enLigne);
        // défait exactement la déclaration : son brut compté (bonus retiré ou limité) et le plafond qu'elle a pris
        Declaree d = reprendreDeclaree(cleDeclaree(uuid, objet, quantite, Math.max(0, montantBrut), canalVente));
        if (d != null) {
            brut = d.brut();
            if (d.prime() > 0) {
                plugin.primes().rendre(d.periode(), uuid, d.prime());
            }
        } else if (article != null) {
            // déclaration trop ancienne ou inconnue : le brut sans le bonus, et rien n'est rendu sur le plafond
            brut = plugin.bonus().sansEvenement(etat, article, plugin.prix().modificateurs(enLigne), brut);
        }
        plugin.totaux().annuler(uuid, brut, verse);
        String cle = article != null ? article.cle : cle(objet);
        String nom = NomsJoueurs.nom(joueur);
        plugin.journal().noter(new Journal.Mouvement(System.currentTimeMillis(), plugin.totaux().aujourdhui(), uuid, nom,
                Journal.Type.VENTE, canalVente, cle, objet.getType().name(), -quantite, -verse, -brut, false));
        if (plugin.reglages().classementCanaux.contains(canalVente)) {
            plugin.classement().retirer(cle, quantite, verse);
        }
        if (plugin.reglages().compteurMontantCanaux.contains(canalVente)) {
            plugin.compteur().ajouterMontant(uuid, -verse);
        }
    }
}
