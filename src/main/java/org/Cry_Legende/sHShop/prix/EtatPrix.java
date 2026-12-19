package org.Cry_Legende.sHShop.prix;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tout ce qui fixe les prix à un instant, figé : le catalogue, les évènements actifs et le cours du marché, ramenés à
 * un multiplicateur par article et par sens. Remplacé d'un bloc quand l'un d'eux change : un prix se lit en temps
 * constant, sans verrou, depuis n'importe quel fil.
 */
public final class EtatPrix {

    public final Catalogue catalogue;
    public final List<Evenements.EvenementPrix> actifs;
    private final double[] evtAchat;
    private final double[] evtVente;
    private final double[] indAchat;
    private final double[] indVente;
    private final double[] indice;
    private final Evenements.EvenementPrix[] evenement;
    private final Evenements.EvenementPrix[][] evenements;
    private final Map<String, String> periodes;

    private EtatPrix(Catalogue catalogue, List<Evenements.EvenementPrix> actifs, double[] evtAchat, double[] evtVente,
                     double[] indAchat, double[] indVente, double[] indice, Evenements.EvenementPrix[] evenement,
                     Evenements.EvenementPrix[][] evenements, Map<String, String> periodes) {
        this.catalogue = catalogue;
        this.actifs = List.copyOf(actifs);
        this.evenements = evenements;
        this.periodes = Map.copyOf(periodes);
        this.evtAchat = evtAchat;
        this.evtVente = evtVente;
        this.indAchat = indAchat;
        this.indVente = indVente;
        this.indice = indice;
        this.evenement = evenement;
    }

    /**
     * @param indices    cours par clé d'article (absent = 1)
     * @param surAchat   le cours s'applique à l'achat
     * @param surVente   le cours s'applique à la vente
     * @param exclusCat  catégories hors du marché
     * @param exclusArt  articles hors du marché (clés)
     */
    public static EtatPrix construire(Catalogue c, List<Evenements.EvenementPrix> actifs, Map<String, Double> indices, boolean marcheActif,
                                      boolean surAchat, boolean surVente, Set<String> exclusCat, Set<String> exclusArt) {
        return construire(c, actifs, indices, marcheActif, surAchat, surVente, exclusCat, exclusArt, Map.of());
    }

    /**
     * @param periodes clé de la période en cours de chaque évènement actif (id -> clé), figée avec les prix : le plafond
     *                 des bonus suit les prix de cet état, jamais l'horloge
     */
    public static EtatPrix construire(Catalogue c, List<Evenements.EvenementPrix> actifs, Map<String, Double> indices, boolean marcheActif,
                                      boolean surAchat, boolean surVente, Set<String> exclusCat, Set<String> exclusArt,
                                      Map<String, String> periodes) {
        int n = c.articles().size();
        double[] ea = new double[n];
        double[] ev = new double[n];
        double[] ia = new double[n];
        double[] iv = new double[n];
        double[] ind = new double[n];
        Evenements.EvenementPrix[] evt = new Evenements.EvenementPrix[n];
        Evenements.EvenementPrix[][] tous = new Evenements.EvenementPrix[n][];
        Arrays.fill(ea, 1.0);
        Arrays.fill(ev, 1.0);
        Arrays.fill(ia, 1.0);
        Arrays.fill(iv, 1.0);
        Arrays.fill(ind, 1.0);
        for (Article a : c.articles()) {
            int i = a.index;
            java.util.List<Evenements.EvenementPrix> vises = null;
            for (Evenements.EvenementPrix e : actifs) {
                if (e.cible(a)) {
                    ea[i] *= e.achat();
                    ev[i] *= e.vente();
                    if (evt[i] == null) {
                        evt[i] = e;
                    }
                    if (vises == null) {
                        vises = new java.util.ArrayList<>(1);
                    }
                    vises.add(e);
                }
            }
            tous[i] = vises == null ? new Evenements.EvenementPrix[0] : vises.toArray(new Evenements.EvenementPrix[0]);
            if (marcheActif && suitLeMarche(a, exclusCat, exclusArt)) {
                Double v = indices.get(a.cle);
                double x = v == null || !Double.isFinite(v) || v <= 0 ? 1.0 : v;
                ind[i] = x;
                if (surAchat) {
                    ia[i] = x;
                }
                if (surVente) {
                    iv[i] = x;
                }
            }
        }
        return new EtatPrix(c, actifs, ea, ev, ia, iv, ind, evt, tous, periodes);
    }

    public static boolean suitLeMarche(Article a, Set<String> exclusCat, Set<String> exclusArt) {
        return a.marche && !exclusCat.contains(a.categorie) && !exclusArt.contains(a.cle);
    }

    public double evenementAchat(Article a) {
        return contient(a) ? evtAchat[a.index] : 1.0;
    }

    public double evenementVente(Article a) {
        return contient(a) ? evtVente[a.index] : 1.0;
    }

    public double marcheAchat(Article a) {
        return contient(a) ? indAchat[a.index] : 1.0;
    }

    public double marcheVente(Article a) {
        return contient(a) ? indVente[a.index] : 1.0;
    }

    /** Cours de l'article (1 = sans effet, ou article hors du marché). */
    public double indice(Article a) {
        return contient(a) ? indice[a.index] : 1.0;
    }

    /** Premier évènement actif qui vise cet article, ou null. */
    public Evenements.EvenementPrix evenement(Article a) {
        return contient(a) ? evenement[a.index] : null;
    }

    /** Tous les évènements actifs qui visent cet article (vide sans évènement). */
    public Evenements.EvenementPrix[] evenements(Article a) {
        return contient(a) ? evenements[a.index] : new Evenements.EvenementPrix[0];
    }

    /**
     * L'évènement dont le plafond compte pour cet article : le premier qui en a un parmi ceux qui le visent, sinon le
     * premier (deux évènements sur le même article : un seul plafond, celui-ci).
     */
    public Evenements.EvenementPrix evenementBonus(Article a) {
        if (!contient(a)) {
            return null;
        }
        for (Evenements.EvenementPrix e : evenements[a.index]) {
            if (e.plafonne()) {
                return e;
            }
        }
        return evenement[a.index];
    }

    /** Un des évènements qui visent cet article exclut-il ce canal du bonus ? */
    public boolean sansBonus(Article a, String canal) {
        for (Evenements.EvenementPrix e : evenements(a)) {
            if (e.sansBonus(canal)) {
                return true;
            }
        }
        return false;
    }

    /** Clé de la période en cours d'un évènement actif de cet état (plafond des bonus) ; son id sans période connue. */
    public String periode(Evenements.EvenementPrix e) {
        String p = periodes.get(e.id());
        return p != null ? p : e.id();
    }

    /**
     * L'article tel qu'il est dans ce catalogue : lui-même, ou celui de même clé quand il vient d'un catalogue remplacé
     * depuis (menu ouvert avant un rechargement) ; null s'il a disparu.
     */
    public Article resoudre(Article a) {
        if (a == null) {
            return null;
        }
        return contient(a) ? a : catalogue.article(a.cle);
    }

    /** Cet état appartient-il à ce catalogue (un article d'un autre catalogue n'y a pas sa place) ? */
    public boolean contient(Article a) {
        return a != null && a.index < evtAchat.length && catalogue.articles().get(a.index) == a;
    }
}
