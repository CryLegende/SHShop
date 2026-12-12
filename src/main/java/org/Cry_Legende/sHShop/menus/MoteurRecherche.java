package org.Cry_Legende.sHShop.menus;

import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.noms.Noms;
import org.Cry_Legende.sHShop.noms.RechercheFloue;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * Recherche d'articles tolérante aux fautes (réglages « recherche » de config.yml) : nom affiché ou français, nom anglais,
 * identifiant de l'objet et de l'article. L'index est refait seulement quand le catalogue ou les réglages changent.
 */
final class MoteurRecherche {

    private record Index(Catalogue catalogue, ConfigurationSection reglage, RechercheFloue moteur, List<Article> articles,
                         List<RechercheFloue.Document> documents) {
    }

    private volatile Index index;

    /** Les articles qui ressemblent au texte, du meilleur au moins bon. */
    List<Article> chercher(SHShop plugin, String texte, int maximum) {
        Catalogue c = plugin.prix().etat().catalogue;
        ConfigurationSection r = plugin.reglages().recherche;
        Index i = index;
        if (i == null || i.catalogue() != c || i.reglage() != r) {
            i = construire(plugin, c, r);
            index = i;
        }
        List<RechercheFloue.Document> docs = i.documents();
        List<Integer> positions = new ArrayList<>(docs.size());
        for (int k = 0; k < docs.size(); k++) {
            positions.add(k);
        }
        RechercheFloue.Resultat<Integer> res = i.moteur().classer(texte, positions, docs::get, maximum);
        List<Article> out = new ArrayList<>(res.trouves().size());
        for (int k : res.trouves()) {
            out.add(i.articles().get(k));
        }
        return out;
    }

    private static Index construire(SHShop plugin, Catalogue c, ConfigurationSection r) {
        RechercheFloue moteur = RechercheFloue.lire(r);
        Noms noms = plugin.noms();
        List<Article> articles = new ArrayList<>();
        List<RechercheFloue.Document> documents = new ArrayList<>();
        for (Article a : c.articles()) {
            if (!a.achetable() && !a.vendable()) {
                continue;
            }
            String francais = noms.francais(a.materiau);
            String principal = a.objet.nom != null ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(Textes.LEGACY.deserialize(a.objet.nom)) : francais;
            documents.add(moteur.document(principal, List.of(francais, noms.anglais(a.materiau), Noms.id(a.materiau), a.id), List.of()));
            articles.add(a);
        }
        return new Index(c, r, moteur, List.copyOf(articles), List.copyOf(documents));
    }
}
