package org.Cry_Legende.sHShop.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.Marche;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Une page d'articles : une catégorie (articles à leur case), ou les résultats d'une recherche (dans les cases de
 * menu.yml). Clic gauche : achat ; clic droit : vente ; shift + clic droit : tout vendre de cet article.
 */
final class MenuArticles extends MenuShop {

    private static final String[] VARIABLES = {"{achat}", "{vente}", "{ligne-cours}", "{ligne-evenement}"};

    private final Menus menus;
    private final Categorie categorie;
    private final String texteRecherche;
    private final List<Article> resultats;
    private final int page;
    private final int pages;
    private final Map<Integer, Article> articles = new HashMap<>();
    private int casePrecedent = -1;
    private int caseRetour = -1;
    private int caseSuivant = -1;

    MenuArticles(SHShop plugin, Menus menus, Player joueur, Categorie categorie, String texteRecherche, List<Article> resultats, int page) {
        super(plugin, joueur);
        this.menus = menus;
        this.categorie = categorie;
        this.texteRecherche = texteRecherche;
        this.resultats = resultats == null ? null : actuels(resultats);
        ConfigMenus.Recherche r = plugin.fichiers().menus().recherche;
        int parPage = Math.max(1, r.cases().length);
        this.pages = categorie != null ? categorie.pages : Math.max(1, (this.resultats.size() + parPage - 1) / parPage);
        this.page = Math.clamp(page, 1, pages);
        if (categorie != null) {
            creer(categorie.lignes, categorie.titre.replace("{page}", String.valueOf(this.page)));
        } else {
            // placeholders sur le modèle seulement : le texte du joueur est posé après, nettoyé, sans jamais passer par eux
            creerBrut(r.lignes(), texte(r.titre().replace("{page}", String.valueOf(this.page))).replace("{texte}", Textes.nettoyer(texteRecherche)));
        }
    }

    @Override
    protected void remplir() {
        EtatPrix etat = plugin.prix().etat();
        MoteurPrix moteur = plugin.prix();
        double[] mods = moteur.modificateurs(joueur);
        if (categorie != null) {
            for (Article a : categorie.articles) {
                if (a.page == page) {
                    poserArticle(a.caseMenu, a, etat, moteur, mods);
                }
            }
            String solde = Montants.nombre(plugin.economie().solde(joueur));
            for (Categorie.Decor d : categorie.decors) {
                if (d.surPage(page) && d.caseMenu() < inventaire.getSize()) {
                    inventaire.setItem(d.caseMenu(), d.objet().construire(t -> texte(t.replace("{solde}", solde)), null, null, 0, plugin.getLogger()));
                }
            }
        } else {
            int[] cases = plugin.fichiers().menus().recherche.cases();
            int debut = (page - 1) * cases.length;
            for (int i = 0; i < cases.length && debut + i < resultats.size(); i++) {
                poserArticle(cases[i], resultats.get(debut + i), etat, moteur, mods);
            }
        }
        ConfigMenus m = plugin.fichiers().menus();
        casePrecedent = categorie != null && categorie.casePrecedent >= 0 ? categorie.casePrecedent : premiere(m.precedent);
        caseRetour = categorie != null && categorie.caseRetour >= 0 ? categorie.caseRetour : premiere(m.retour);
        caseSuivant = categorie != null && categorie.caseSuivant >= 0 ? categorie.caseSuivant : premiere(m.suivant);
        if (page > 1) {
            bouton(casePrecedent, m.precedent);
        } else {
            casePrecedent = -1;
        }
        if (page < pages) {
            bouton(caseSuivant, m.suivant);
        } else {
            caseSuivant = -1;
        }
        bouton(caseRetour, m.retour);
        remplissage(categorie != null ? categorie.remplissage : m.recherche.remplissage());
    }

    private static int premiere(ConfigMenus.Bouton b) {
        return b == null ? -1 : b.premiere();
    }

    private void bouton(int c, ConfigMenus.Bouton b) {
        if (b != null && c >= 0 && c < inventaire.getSize()) {
            inventaire.setItem(c, objet(b.objet(), null, null, 0));
        }
    }

    private void poserArticle(int c, Article article, EtatPrix etat, MoteurPrix moteur, double[] mods) {
        Article a = etat.resoudre(article);
        if (a == null || c < 0 || c >= inventaire.getSize()) {
            return;
        }
        inventaire.setItem(c, objet(a.objet, a.materiau, lore(plugin, a, etat, moteur, mods), 0));
        articles.put(c, a);
    }

    /** Les lignes de lore-article pour ce joueur ; une ligne dont une variable est vide disparaît. */
    static List<Component> lore(SHShop plugin, Article a, EtatPrix etat, MoteurPrix moteur, double[] mods) {
        double achat = moteur.achat(etat, a, mods);
        double vente = moteur.vente(etat, a, mods);
        String[] valeurs = {achat > 0 ? Montants.nombre(achat) : "", vente > 0 ? Montants.nombre(vente) : "",
                ligneCours(plugin, a, etat), ligneEvenement(plugin, a, etat)};
        List<Component> out = new ArrayList<>();
        for (String ligne : plugin.fichiers().menus().loreArticle) {
            String l = ligne;
            boolean garder = true;
            for (int i = 0; i < VARIABLES.length; i++) {
                if (l.contains(VARIABLES[i])) {
                    if (valeurs[i].isEmpty()) {
                        garder = false;
                        break;
                    }
                    l = l.replace(VARIABLES[i], valeurs[i]);
                }
            }
            if (garder) {
                out.add(Textes.objet(l));
            }
        }
        return out;
    }

    static String ligneCours(SHShop plugin, Article a, EtatPrix etat) {
        int p = Marche.pourcent(etat.indice(a));
        if (p == 0 || !(plugin.reglages().marcheVente || plugin.reglages().marcheAchat)) {
            return "";
        }
        return plugin.textes().texte(p > 0 ? "lore.cours-hausse" : "lore.cours-baisse", "pourcent", (p > 0 ? "+" : "") + p);
    }

    static String ligneEvenement(SHShop plugin, Article a, EtatPrix etat) {
        Evenements.EvenementPrix e = etat.evenement(a);
        if (e == null) {
            return "";
        }
        boolean achat = Math.abs(e.achat() - 1) > 1e-9 && a.achetable();
        boolean vente = Math.abs(e.vente() - 1) > 1e-9 && a.vendable();
        if (!achat && !vente) {
            return "";
        }
        String cle = achat && vente ? "lore.evenement-les-deux" : achat ? "lore.evenement-achat" : "lore.evenement-vente";
        return plugin.textes().texte(cle, "nom", e.nom(), "achat", Evenements.EvenementPrix.pourcent(e.achat()),
                "vente", Evenements.EvenementPrix.pourcent(e.vente()));
    }

    @Override
    public void clic(int slot, ClickType type) {
        if (slot == casePrecedent || slot == caseSuivant) {
            int cible = slot == casePrecedent ? page - 1 : page + 1;
            plugin.reglages().sonPage.jouer(joueur);
            menus.plusTard(joueur, () -> rouvrir(cible));
            return;
        }
        if (slot == caseRetour) {
            plugin.reglages().sonNavigation.jouer(joueur);
            menus.plusTard(joueur, () -> menus.ouvrirPrincipal(joueur));
            return;
        }
        Article a = actuel(articles.get(slot));
        if (a == null) {
            return;
        }
        Runnable retour = () -> rouvrir(page);
        switch (type) {
            case LEFT -> {
                if (!a.achetable()) {
                    plugin.textes().envoyer(joueur, "achat.impossible");
                    plugin.reglages().sonRefus.jouer(joueur);
                    return;
                }
                plugin.reglages().sonClic.jouer(joueur);
                menus.plusTard(joueur, () -> menus.ouvrirQuantite(joueur, a, true, 1, retour));
            }
            case RIGHT -> {
                if (!a.vendable()) {
                    plugin.textes().envoyer(joueur, "vente.impossible");
                    plugin.reglages().sonRefus.jouer(joueur);
                    return;
                }
                plugin.reglages().sonClic.jouer(joueur);
                menus.plusTard(joueur, () -> menus.ouvrirQuantite(joueur, a, false, 1, retour));
            }
            case SHIFT_RIGHT -> {
                if (plugin.actions().vendreArticle(joueur, a, "menu", "vente.article-tout")) {
                    menus.plusTard(joueur, retour);
                }
            }
            default -> {
                // autres clics ignorés
            }
        }
    }

    /** Les articles de la recherche tels qu'ils sont dans le catalogue en place (un rechargement en a peut-être retiré). */
    private List<Article> actuels(List<Article> l) {
        List<Article> out = new ArrayList<>(l.size());
        for (Article a : l) {
            Article x = actuel(a);
            if (x != null) {
                out.add(x);
            }
        }
        return out;
    }

    /** Rouvre ce menu (à jour) à cette page. */
    private void rouvrir(int p) {
        if (categorie != null) {
            Categorie c = plugin.prix().etat().catalogue.categorie(categorie.id);
            if (c != null) {
                menus.ouvrirCategorie(joueur, c, Math.min(p, c.pages), false);
            }
        } else {
            menus.ouvrirRecherche(joueur, texteRecherche, resultats, p);
        }
    }
}
