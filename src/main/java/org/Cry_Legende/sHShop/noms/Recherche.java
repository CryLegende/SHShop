package org.Cry_Legende.sHShop.noms;

import java.util.List;

/**
 * Recherche d'un objet par ce qu'un joueur tape (voir {@link RechercheFloue}) : un nom exact d'un seul objet le choisit ;
 * sinon les objets les plus proches sont proposés, le meilleur d'abord.
 */
public final class Recherche<T> {

    /** Un objet cherchable et tous ses noms. */
    public record Entree<T>(T objet, RechercheFloue.Document document) {
    }

    /** exact : l'objet choisi (ou null) ; candidats : ceux qui ressemblent, quand rien n'est exact. */
    public record Resultat<T>(T exact, List<T> candidats) {
    }

    private final RechercheFloue moteur;
    private final List<Entree<T>> entrees;

    public Recherche(RechercheFloue moteur, List<Entree<T>> entrees) {
        this.moteur = moteur;
        this.entrees = entrees;
    }

    /** Entrée d'un objet : le nom qu'on lui voit et ses autres noms (anglais, identifiant, nom donné…). */
    public static <T> Entree<T> entree(RechercheFloue moteur, T objet, String libelle, List<String> noms) {
        return new Entree<>(objet, moteur.document(libelle, noms, List.of()));
    }

    public Resultat<T> chercher(String texte, int maximum) {
        RechercheFloue.Resultat<Entree<T>> r = this.moteur.classer(texte, this.entrees, Entree::document, Math.max(0, maximum));
        if (r.exact() != null) {
            return new Resultat<>(r.exact().objet(), List.of());
        }
        if (maximum <= 0) {
            return new Resultat<>(null, List.of());
        }
        return new Resultat<>(null, r.trouves().stream().map(Entree::objet).toList());
    }
}
