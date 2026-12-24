package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHShop.boutique.Ventes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Les prix d'une seule vente au bâton, pour un seul joueur : un objet déjà vu dans cette vente (même type, mêmes données)
 * n'est pas recalculé. Un coffre plein, c'est des milliers de piles des mêmes quelques objets. À jeter après la vente :
 * les prix peuvent changer ensuite. Un bâton posé dans le conteneur ne se vend jamais.
 */
final class Tarif {

    /**
     * Variantes retenues par type : au-delà (cartes, arcs abîmés d'une ferme, tous différents), le prix est recalculé
     * au lieu de comparer chaque pile à une liste qui grandit sans fin.
     */
    private static final int VARIANTES_MAX = 16;

    /** Un objet vu dans la vente : son prix à l'unité et ce que la vente en a pris. */
    static final class Lot {
        final ItemStack modele;
        final double unite;
        final Article article;
        long quantite;
        double valeur;
        double estime;

        Lot(ItemStack modele, double unite, Article article) {
            this.modele = modele;
            this.unite = unite;
            this.article = article;
        }
    }

    private final Player joueur;
    private final MoteurPrix moteur;
    private final EtatPrix etat;
    private final double[] mods;
    private final Ventes ventes;
    private final Predicate<ItemStack> estUnBaton;
    private final Map<Material, List<Lot>> connus = new EnumMap<>(Material.class);
    /** Les lots de la vente, un par type d'objet et variante, dans l'ordre où ils sont apparus. */
    private final List<Lot> lots = new ArrayList<>();
    /** Piles acceptées par {@link #vendable}, avec leur lot. */
    private final Map<ItemStack, Lot> acceptees = new java.util.IdentityHashMap<>();
    private Lot dernier;

    Tarif(Player joueur, MoteurPrix moteur, Ventes ventes, Predicate<ItemStack> estUnBaton) {
        this.joueur = joueur;
        this.moteur = moteur;
        this.etat = moteur.etat();
        this.mods = moteur.modificateurs(joueur);
        this.ventes = ventes;
        this.estUnBaton = estUnBaton;
    }

    /**
     * Le test d'une vente : la pile se vend-elle ? Le lot trouvé est retenu pour cette pile même (par identité) : le
     * conteneur qui rend les piles qu'il a acceptées évite de les chercher une seconde fois.
     */
    boolean vendable(ItemStack objet) {
        if (objet == null || objet.isEmpty()) {
            return false;
        }
        Lot l = lot(objet);
        if (l.unite <= 0) {
            return false;
        }
        acceptees.put(objet, l);
        return true;
    }

    /**
     * Compte un contenu sans rien retirer (prix montré avant la vente) : les piles que le conteneur rend, pas celles qu'il
     * fait essayer (une réserve de shop essaie un seul exemplaire de chaque objet).
     */
    void estimer(List<ItemStack> piles) {
        for (ItemStack pile : piles) {
            if (pile == null || pile.isEmpty()) {
                continue;
            }
            Lot l = lotDe(pile);
            if (l.unite > 0) {
                l.estime += l.unite * pile.getAmount();
            }
        }
    }

    /**
     * Ce que la vente estimée rapporterait vraiment à ce joueur : bonus d'évènement retiré sur un canal sans bonus et
     * limité à son plafond (sans rien prendre dessus), {@code multiplicateur} du bâton compris.
     */
    double estimationAjustee(org.Cry_Legende.sHShop.boutique.Bonus bonus, String canal, double multiplicateur) {
        List<org.Cry_Legende.sHShop.boutique.Bonus.Ligne> lignes = new ArrayList<>();
        double horsCatalogue = 0;
        for (Lot l : lots) {
            if (l.estime <= 0) {
                continue;
            }
            if (l.article == null) {
                horsCatalogue += l.estime * multiplicateur;
            } else {
                lignes.add(new org.Cry_Legende.sHShop.boutique.Bonus.Ligne(l.article, l.estime * multiplicateur));
            }
        }
        return horsCatalogue + bonus.estimer(joueur.getUniqueId(), etat, mods, lignes, canal);
    }

    /** Une pile retirée par la vente : comptée dans son lot. Rend sa valeur (prix d'un exemplaire fois la quantité). */
    double compter(ItemStack pile) {
        Lot l = lotDe(pile);
        if (l.unite <= 0) {
            return 0;
        }
        double v = l.unite * pile.getAmount();
        l.quantite += pile.getAmount();
        l.valeur += v;
        return v;
    }

    /** Les lots qui ont reçu des piles vendues. */
    List<Lot> vendus() {
        List<Lot> out = new ArrayList<>();
        for (Lot l : lots) {
            if (l.quantite > 0) {
                out.add(l);
            }
        }
        return out;
    }

    /** Le lot d'une pile rendue par le conteneur : celui trouvé quand elle a été essayée, sinon cherché. */
    private Lot lotDe(ItemStack pile) {
        Lot connu = acceptees.get(pile);
        return connu != null ? connu : lot(pile);
    }

    private Lot lot(ItemStack objet) {
        Lot d = dernier;
        if (d != null && d.modele.getType() == objet.getType() && d.modele.isSimilar(objet)) {
            return d;
        }
        List<Lot> memeType = connus.computeIfAbsent(objet.getType(), t -> new ArrayList<>(1));
        for (Lot l : memeType) {
            if (l.modele.isSimilar(objet)) {
                dernier = l;
                return l;
            }
        }
        Article a = article(objet);
        Lot l = new Lot(objet.asOne(), a == null ? 0 : prix(a), a);
        // une variante hors de la liste n'est pas retenue, mais ce qu'elle vend compte quand même (lot à part)
        lots.add(l);
        if (memeType.size() < VARIANTES_MAX) {
            memeType.add(l);
        }
        dernier = l;
        return l;
    }

    /** L'article vendu pour cet objet, ou null s'il ne se vend pas (bâton, article protégé, aucun article). */
    private Article article(ItemStack objet) {
        if (estUnBaton.test(objet)) {
            return null;
        }
        Article a = etat.catalogue.pourVente(objet, joueur);
        return a == null || ventes.protege(a, objet) ? null : a;
    }

    private double prix(Article a) {
        double v = moteur.vente(etat, a, mods);
        return v > 0 ? v : 0;
    }
}
