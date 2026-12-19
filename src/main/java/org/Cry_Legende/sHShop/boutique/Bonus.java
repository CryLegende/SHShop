package org.Cry_Legende.sHShop.boutique;

import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Primes;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.MoteurPrix;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le bonus des évènements de prix, joueur par joueur : la part d'une vente (ou l'économie d'un achat) qui vient de
 * l'évènement, retirée sur un canal sans bonus (vente automatique des coffres) et limitée au plafond du joueur pour la
 * période. La période est celle que l'état des prix a figée avec ses prix (jamais l'horloge). Les prix des menus le
 * suivent : un joueur au plafond voit et touche le prix normal.
 */
public final class Bonus {

    /** Montant d'une vente ou d'un achat après bonus, la part de bonus prise sur le plafond et sa période. */
    public record Ajuste(double montant, double prime, String periode, Evenements.EvenementPrix evenement, boolean plafondAtteint) {
        static Ajuste tel(double montant) {
            return new Ajuste(montant, 0, null, null, false);
        }
    }

    /** Une ligne d'estimation : un article et son montant au prix avec évènement. */
    public record Ligne(Article article, double brut) {
    }

    private final SHShop plugin;

    public Bonus(SHShop plugin) {
        this.plugin = plugin;
    }

    private Primes primes() {
        return plugin.primes();
    }

    /** Ce qui reste du plafond de ce joueur pour l'évènement qui compte sur cet article (MAX_VALUE sans plafond). */
    private double reste(UUID joueur, EtatPrix etat, Evenements.EvenementPrix e) {
        return e == null || !e.plafonne() || joueur == null ? Double.MAX_VALUE
                : primes().reste(etat.periode(e), joueur, e.plafond());
    }

    /** Ce joueur a-t-il encore droit au bonus de l'évènement qui touche cet article (vrai sans évènement) ? */
    public boolean possible(UUID joueur, EtatPrix etat, Article a) {
        Article x = etat.resoudre(a);
        return x == null || reste(joueur, etat, etat.evenementBonus(x)) > 0.004;
    }

    /** {sans évènement, avec évènement} d'une unité vendue, ou null si l'article ne se vend pas. */
    private double[] unites(EtatPrix etat, Article a, double[] mods) {
        MoteurPrix m = plugin.prix();
        double avec = m.vente(etat, a, mods, true);
        double sans = m.vente(etat, a, mods, false);
        return avec > 0 && sans > 0 ? new double[]{sans, avec} : null;
    }

    /**
     * Une vente de {@code brut} (calculée au prix avec évènement, facteurs de l'appelant compris) de cet article : rend ce
     * qu'elle rapporte une fois le bonus retiré (canal sans bonus) ou limité au plafond. {@code reserver} : le bonus
     * accordé est pris sur le plafond du joueur (vente faite) ; sinon c'est une estimation.
     */
    public Ajuste vente(UUID joueur, EtatPrix etat, Article article, double[] mods, double brut, String canal, boolean reserver) {
        Article a = etat.resoudre(article);
        Evenements.EvenementPrix e = a == null ? null : etat.evenementBonus(a);
        if (e == null || joueur == null || !(brut > 0)) {
            return Ajuste.tel(brut);
        }
        double[] u = unites(etat, a, mods);
        if (u == null || Math.abs(u[0] - u[1]) < 1e-9) {
            return Ajuste.tel(brut);
        }
        double brutSans = MoteurPrix.arrondir(brut * u[0] / u[1]);
        if (u[0] > u[1]) {
            // l'évènement baisse la vente (achat moins cher, vente ramenée au prix d'achat) : un joueur qui a touché tout
            // son plafond achète au prix normal, il revend donc aussi au prix normal
            return reste(joueur, etat, e) <= 0.004 ? new Ajuste(brutSans, 0, null, e, false) : Ajuste.tel(brut);
        }
        if (etat.sansBonus(a, canal)) {
            return new Ajuste(brutSans, 0, null, e, false);
        }
        return accorder(joueur, etat, e, brutSans, MoteurPrix.arrondir(brut - brutSans), reserver, true);
    }

    /**
     * Estimation d'une vente de plusieurs articles (confirmation du bâton, menu de dépôt) : le plafond est pris une fois
     * pour l'ensemble, comme à la vente faite, sans rien réserver.
     */
    public double estimer(UUID joueur, EtatPrix etat, double[] mods, List<Ligne> lignes, String canal) {
        double total = 0;
        Map<Evenements.EvenementPrix, Double> bonusParEvt = new HashMap<>();
        for (Ligne l : lignes) {
            Article a = etat.resoudre(l.article());
            if (a == null || !(l.brut() > 0)) {
                continue;
            }
            Evenements.EvenementPrix e = etat.evenementBonus(a);
            double[] u = e == null || joueur == null ? null : unites(etat, a, mods);
            if (u == null || Math.abs(u[0] - u[1]) < 1e-9) {
                total += l.brut();
                continue;
            }
            double sans = l.brut() * u[0] / u[1];
            if (u[0] > u[1]) {
                total += reste(joueur, etat, e) <= 0.004 ? sans : l.brut();
            } else if (etat.sansBonus(a, canal)) {
                total += sans;
            } else {
                total += sans;
                bonusParEvt.merge(e, l.brut() - sans, Double::sum);
            }
        }
        for (Map.Entry<Evenements.EvenementPrix, Double> b : bonusParEvt.entrySet()) {
            total += Math.min(b.getValue(), reste(joueur, etat, b.getKey()));
        }
        return MoteurPrix.arrondir(total);
    }

    /**
     * Un achat de {@code quantite} unités : rend ce qu'il coûte une fois l'économie de l'évènement limitée au plafond du
     * joueur. {@code reserver} : l'économie accordée est prise sur le plafond (achat fait) ; sinon c'est une estimation.
     */
    public Ajuste achat(UUID joueur, EtatPrix etat, Article article, double[] mods, long quantite, String canal, boolean reserver) {
        MoteurPrix m = plugin.prix();
        Article a = etat.resoudre(article);
        double avec = a == null ? -1 : m.achat(etat, a, mods, true);
        double total = MoteurPrix.total(Math.max(0, avec), quantite);
        Evenements.EvenementPrix e = a == null ? null : etat.evenementBonus(a);
        if (e == null || joueur == null || avec < 0) {
            return Ajuste.tel(total);
        }
        double sans = m.achat(etat, a, mods, false);
        if (sans < 0 || sans <= avec + 1e-9) {
            return Ajuste.tel(total);
        }
        double totalSans = MoteurPrix.total(sans, quantite);
        if (etat.sansBonus(a, canal)) {
            return new Ajuste(totalSans, 0, null, e, false);
        }
        return accorder(joueur, etat, e, totalSans, MoteurPrix.arrondir(totalSans - total), reserver, false);
    }

    /** Prix d'achat d'une unité tel que ce joueur le paierait maintenant (prix normal une fois son plafond atteint). */
    public double uniteAchat(UUID joueur, EtatPrix etat, Article a, double[] mods) {
        return plugin.prix().achat(etat, a, mods, possible(joueur, etat, a));
    }

    private Ajuste accorder(UUID joueur, EtatPrix etat, Evenements.EvenementPrix e, double sansBonus, double bonus, boolean reserver,
                            boolean vente) {
        String periode = etat.periode(e);
        double accorde;
        if (reserver) {
            accorde = primes().reserver(periode, joueur, bonus, e.plafond());
        } else {
            accorde = MoteurPrix.arrondir(Math.min(bonus, primes().reste(periode, joueur, e.plafond())));
        }
        boolean atteint = e.plafonne() && accorde > 0 && primes().reste(periode, joueur, e.plafond()) <= 0.004;
        double montant = vente ? sansBonus + accorde : sansBonus - accorde;
        return new Ajuste(MoteurPrix.arrondir(montant), accorde, periode, e, atteint);
    }

    /** Rend le bonus d'une vente ou d'un achat annulé. */
    public void annuler(UUID joueur, Ajuste a) {
        if (a != null && a.prime() > 0) {
            primes().rendre(a.periode(), joueur, a.prime());
        }
    }

    /**
     * Le barème du joueur a gardé {@code part} (0..1) de la vente : le bonus n'est compté sur le plafond que pour ce
     * qu'il touche vraiment ; le reste lui est rendu. Rend le bonus vraiment touché.
     */
    public double apresBareme(UUID joueur, List<Ajuste> ajustes, double part) {
        double touche = 0;
        double p = Math.clamp(part, 0, 1);
        for (Ajuste a : ajustes) {
            if (a == null || a.prime() <= 0) {
                continue;
            }
            double garde = MoteurPrix.arrondir(a.prime() * p);
            if (a.prime() - garde > 0.004) {
                primes().rendre(a.periode(), joueur, a.prime() - garde);
            }
            touche += garde;
        }
        return MoteurPrix.arrondir(touche);
    }

    /** Bonus touché par ce joueur pendant la période en cours de cet évènement. */
    public double touche(UUID joueur, Evenements.EvenementPrix e) {
        return joueur == null ? 0 : primes().bonus(plugin.periode(e), joueur);
    }

    /** Bonus touché par ce joueur pendant les périodes en cours de tous les évènements actifs. */
    public double toucheTotal(UUID joueur, EtatPrix etat) {
        double t = 0;
        for (Evenements.EvenementPrix e : etat.actifs) {
            t += joueur == null ? 0 : primes().bonus(etat.periode(e), joueur);
        }
        return t;
    }

    /** {@code brut} (au prix avec évènement) ramené au prix sans évènement ; tel quel si l'évènement n'augmente pas la vente. */
    public double sansEvenement(EtatPrix etat, Article article, double[] mods, double brut) {
        Article a = etat.resoudre(article);
        if (a == null || etat.evenementBonus(a) == null) {
            return brut;
        }
        double[] u = unites(etat, a, mods);
        return u != null && u[0] < u[1] - 1e-9 ? MoteurPrix.arrondir(brut * u[0] / u[1]) : brut;
    }
}
