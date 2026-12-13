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
        long quantite;
        double valeur;

        Lot(ItemStack modele, double unite) {
            this.modele = modele;
            this.unite = unite;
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
    private double estimation;

    Tarif(Player joueur, MoteurPrix moteur, Ventes ventes, Predicate<ItemStack> estUnBaton) {
        this.joueur = joueur;
        this.moteur = moteur;
        this.etat = moteur.etat();
        this.mods = moteur.modificateurs(joueur);
        this.ventes = ventes;
        this.estUnBaton = estUnBaton;
    }

    /** Prix d'un exemplaire, ou 0 s'il ne se vend pas. */
    double unite(ItemStack objet) {
        return objet == null || objet.isEmpty() ? 0 : lot(objet).unite;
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

    /** Valeur d'un contenu sans rien retirer (prix montré avant la vente) : ajoute la pile si elle se vend. */
    boolean estimer(ItemStack objet) {
        if (objet == null || objet.isEmpty()) {
            return false;
        }
        Lot l = lot(objet);
        if (l.unite <= 0) {
            return false;
        }
        estimation += l.unite * objet.getAmount();
        return true;
    }

    double estimation() {
        return estimation;
    }

    /** Une pile retirée par la vente : comptée dans son lot. Rend sa valeur (prix d'un exemplaire fois la quantité). */
    double compter(ItemStack pile) {
        Lot connu = acceptees.get(pile);
        Lot l = connu != null ? connu : lot(pile);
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
        Lot l = new Lot(objet.asOne(), prix(objet));
        // une variante hors de la liste n'est pas retenue, mais ce qu'elle vend compte quand même (lot à part)
        lots.add(l);
        if (memeType.size() < VARIANTES_MAX) {
            memeType.add(l);
        }
        dernier = l;
        return l;
    }

    private double prix(ItemStack objet) {
        if (estUnBaton.test(objet)) {
            return 0;
        }
        Article a = etat.catalogue.pourVente(objet, joueur);
        if (a == null || ventes.protege(a, objet)) {
            return 0;
        }
        double v = moteur.vente(etat, a, mods);
        return v > 0 ? v : 0;
    }
}
