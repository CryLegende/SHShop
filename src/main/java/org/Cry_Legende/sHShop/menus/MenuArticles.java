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
    private final String titreModele;
    private final List<Article> resultats;
    private final int page;
    private final int pages;
    private final Map<Integer, Article> articles = new HashMap<>();
    private int casePrecedent = -1;
    private int caseRetour = -1;
    private int caseSuivant = -1;

    MenuArticles(SHShop plugin, Menus menus, Player joueur, Categorie categorie, String texteRecherche, List<Article> resultats, int page) {
        this(plugin, menus, joueur, categorie, texteRecherche, resultats, page, null);
    }

    /** {@code titreModele} : titre d'une liste d'articles autre qu'une recherche ({texte}, {page}) ; null = recherche. */
    MenuArticles(SHShop plugin, Menus menus, Player joueur, Categorie categorie, String texteRecherche, List<Article> resultats, int page,
                 String titreModele) {
        super(plugin, joueur);
        this.menus = menus;
        this.categorie = categorie;
        this.texteRecherche = texteRecherche;
        this.titreModele = titreModele;
        this.resultats = resultats == null ? null : actuels(resultats);
        ConfigMenus.Recherche r = plugin.fichiers().menus().recherche;
        int parPage = Math.max(1, r.cases().length);
        this.pages = categorie != null ? categorie.pages : Math.max(1, (this.resultats.size() + parPage - 1) / parPage);
        this.page = Math.clamp(page, 1, pages);
        if (categorie != null) {
            creer(categorie.lignes, categorie.titre.replace("{page}", String.valueOf(this.page)));
        } else {
            // placeholders sur le modèle seulement : le texte du joueur est posé après, nettoyé, sans jamais passer par eux
            String modele = titreModele != null ? titreModele : r.titre();
            creerBrut(r.lignes(), texte(modele.replace("{page}", String.valueOf(this.page))).replace("{texte}", Textes.nettoyer(texteRecherche)));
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
        inventaire.setItem(c, objet(a.objet, a.materiau, lore(plugin, joueur.getUniqueId(), a, etat, moteur, mods), 0));
        articles.put(c, a);
    }

    /**
     * Les lignes de lore-article pour ce joueur ; une ligne dont une variable est vide disparaît. Un joueur qui a touché
     * tout le bonus d'un évènement plafonné voit le prix normal.
     */
    static List<Component> lore(SHShop plugin, java.util.UUID joueur, Article a, EtatPrix etat, MoteurPrix moteur, double[] mods) {
        boolean bonus = plugin.bonus().possible(joueur, etat, a);
        double achat = moteur.achat(etat, a, mods, bonus);
        double vente = moteur.vente(etat, a, mods, bonus);
        String[] valeurs = {achat > 0 ? Montants.nombre(achat) : "", vente > 0 ? Montants.nombre(vente) : "",
                ligneCours(plugin, a, etat), ligneEvenement(plugin, a, etat, moteur, mods, bonus)};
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

    /**
     * Ligne de l'évènement de prix qui touche l'article : son effet réel pour ce joueur (pourcentage calculé sur les prix,
     * une vente ramenée au prix d'achat compte pour ce qu'elle rapporte vraiment) et le prix normal, barré. Le bonus
     * entièrement touché : la ligne le dit.
     */
    static String ligneEvenement(SHShop plugin, Article a, EtatPrix etat, MoteurPrix moteur, double[] mods, boolean bonus) {
        Evenements.EvenementPrix e = etat.evenement(a);
        if (e == null) {
            return "";
        }
        double achatAvec = moteur.achat(etat, a, mods, true);
        double achatSans = moteur.achat(etat, a, mods, false);
        double venteAvec = moteur.vente(etat, a, mods, true);
        double venteSans = moteur.vente(etat, a, mods, false);
        boolean achat = a.achetable() && achatAvec >= 0 && achatSans > 0 && Math.abs(achatAvec - achatSans) > 1e-9;
        boolean vente = a.vendable() && venteAvec > 0 && venteSans > 0 && Math.abs(venteAvec - venteSans) > 1e-9;
        if (!achat && !vente) {
            return "";
        }
        if (!bonus) {
            return plugin.textes().texte("lore.evenement-plafond", "nom", e.nom(), "plafond", Montants.nombre(e.plafond()));
        }
        String cle = achat && vente ? "lore.evenement-les-deux" : achat ? "lore.evenement-achat" : "lore.evenement-vente";
        return plugin.textes().texte(cle, "nom", e.nom(),
                "achat", achat ? Evenements.EvenementPrix.pourcent(achatAvec / achatSans) : "",
                "vente", vente ? Evenements.EvenementPrix.pourcent(venteAvec / venteSans) : "",
                "achat-normal", achatSans > 0 ? Montants.nombre(achatSans) : "",
                "vente-normal", venteSans > 0 ? Montants.nombre(venteSans) : "");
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
            menus.ouvrirListe(joueur, texteRecherche, resultats, p, titreModele);
        }
    }
}
