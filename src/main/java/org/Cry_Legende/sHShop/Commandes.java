package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.batons.Baton;
import org.Cry_Legende.sHShop.batons.Batons;
import org.Cry_Legende.sHShop.batons.ObjetsBatons;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.catalogue.Categorie;
import org.Cry_Legende.sHShop.donnees.Base;
import org.Cry_Legende.sHShop.donnees.Classement;
import org.Cry_Legende.sHShop.donnees.CoursMarche;
import org.Cry_Legende.sHShop.menus.Menus;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /shop, /vendre (et /sell), /rachat et /shshop. */
final class Commandes implements TabExecutor {

    private static final List<String> ADMIN = List.of("reload", "journal", "stats", "marche", "prix", "evenement", "top", "baton");
    private static final List<String> VENDRE = List.of("tout", "pages", "main", "maintout");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    /** Cent ans : au-delà, une faute de frappe (sans durée, un évènement reste lancé jusqu'à stop). */
    private static final long DUREE_MAX = 36_500 * 86_400_000L;

    private final SHShop plugin;
    private final Menus menus;

    Commandes(SHShop plugin, Menus menus) {
        this.plugin = plugin;
        this.menus = menus;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender s, @NotNull Command c, @NotNull String label, @NotNull String[] a) {
        switch (c.getName().toLowerCase(Locale.ROOT)) {
            case "shop" -> shop(s, a);
            case "vendre", "sell" -> vendre(s, a);
            case "rachat" -> rachat(s, a);
            default -> admin(s, a);
        }
        return true;
    }

    private Textes t() {
        return plugin.textes();
    }

    // ------------------------------------------------------------------ /shop

    private void shop(CommandSender s, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("reload") && s.hasPermission("shshop.admin.reload")) {
            plugin.recharger(s);
            return;
        }
        if (!(s instanceof Player p)) {
            t().envoyer(s, "commun.joueur-seulement");
            return;
        }
        if (!p.hasPermission("shshop.use")) {
            t().envoyer(p, "commun.inconnue");
            return;
        }
        plugin.surFilDuJoueur(p, () -> {
            if (!plugin.actions().ouverte(p)) {
                return;
            }
            if (a.length == 0) {
                menus.ouvrirPrincipal(p);
                return;
            }
            Categorie cat = plugin.prix().etat().catalogue.categorie(a[0]);
            if (cat == null) {
                t().envoyer(p, "boutique.shop-inconnu");
                return;
            }
            int page = 1;
            if (a.length >= 2) {
                try {
                    page = Integer.parseInt(a[1]);
                } catch (NumberFormatException e) {
                    page = -1;
                }
            }
            menus.ouvrirCategorie(p, cat, page, true);
        });
    }

    // ------------------------------------------------------------------ /vendre

    private void vendre(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            t().envoyer(s, "commun.joueur-seulement");
            return;
        }
        if (a.length == 0) {
            if (!p.hasPermission("shshop.vendre")) {
                t().envoyer(p, "commun.inconnue");
                return;
            }
            plugin.surFilDuJoueur(p, () -> {
                if (plugin.actions().ouverte(p)) {
                    menus.ouvrirDepot(p);
                }
            });
            return;
        }
        String sous = switch (a[0].toLowerCase(Locale.ROOT)) {
            case "tout", "all", "a" -> "tout";
            case "pages", "allpages" -> "pages";
            case "main", "hand", "h" -> "main";
            case "maintout", "handall", "ha" -> "maintout";
            default -> null;
        };
        if (sous == null) {
            List<String> permis = VENDRE.stream().filter(x -> p.hasPermission("shshop.vendre." + x)).toList();
            // « /sell pierre » d'un débutant : sans /vendre main, un seul objet se vend par le menu de dépôt
            boolean parLeMenu = p.hasPermission("shshop.vendre") && !permis.contains("main") && !permis.contains("maintout");
            t().envoyer(p, parLeMenu ? "vente.usage-objet" : permis.isEmpty() ? "commun.inconnue" : "vente.usage",
                    "sous-commandes", String.join("|", permis));
            return;
        }
        if (!p.hasPermission("shshop.vendre." + sous)) {
            t().envoyer(p, "commun.inconnue");
            return;
        }
        String quantite = a.length >= 2 ? a[1] : null;
        plugin.surFilDuJoueur(p, () -> {
            switch (sous) {
                case "tout" -> plugin.actions().vendreTout(p);
                case "pages" -> plugin.actions().vendrePages(p);
                case "main" -> plugin.actions().vendreMain(p, quantite);
                default -> plugin.actions().vendreMainTout(p);
            }
        });
    }

    // ------------------------------------------------------------------ /rachat

    private void rachat(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            t().envoyer(s, "commun.joueur-seulement");
            return;
        }
        if (a.length >= 1 && p.hasPermission("shshop.admin.rachat")) {
            OfflinePlayer cible = joueur(a[0]);
            if (cible == null) {
                t().envoyer(p, "commun.joueur-inconnu", "joueur", a[0]);
                return;
            }
            String nom = cible.getName() == null ? a[0] : cible.getName();
            plugin.surFilDuJoueur(p, () -> menus.ouvrirRachat(p, cible.getUniqueId(), nom, !cible.getUniqueId().equals(p.getUniqueId()), 0));
            return;
        }
        if (!p.hasPermission("shshop.rachat")) {
            t().envoyer(p, "commun.inconnue");
            return;
        }
        plugin.surFilDuJoueur(p, () -> menus.ouvrirRachat(p, p.getUniqueId(), p.getName(), false, 0));
    }

    private static OfflinePlayer joueur(String nom) {
        Player en = Bukkit.getPlayerExact(nom);
        return en != null ? en : Bukkit.getOfflinePlayerIfCached(nom);
    }

    // ------------------------------------------------------------------ /shshop

    private void admin(CommandSender s, String[] a) {
        String sous = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        if (!ADMIN.contains(sous) || !s.hasPermission("shshop.admin." + sous)) {
            List<String> permis = ADMIN.stream().filter(x -> s.hasPermission("shshop.admin." + x)).toList();
            t().envoyer(s, permis.isEmpty() ? "commun.inconnue" : "admin.usage", "sous-commandes", String.join("|", permis));
            return;
        }
        switch (sous) {
            case "reload" -> plugin.recharger(s);
            case "journal" -> journal(s, a);
            case "stats" -> stats(s, a);
            case "marche" -> marche(s, a);
            case "prix" -> prix(s, a);
            case "evenement" -> evenement(s, a);
            case "baton" -> baton(s, a);
            default -> top(s);
        }
    }

    // ------------------------------------------------------------------ /shshop baton

    private void baton(CommandSender s, String[] a) {
        Batons b = plugin.batons();
        String action = a.length < 2 ? "" : a[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list", "liste" -> {
                List<Baton> tous = b.objets().config().tous();
                if (tous.isEmpty()) {
                    t().envoyer(s, "admin.baton.aucun");
                    return;
                }
                t().envoyer(s, "admin.baton.titre", "nombre", String.valueOf(tous.size()));
                for (Baton x : tous) {
                    t().envoyer(s, "admin.baton.ligne", "baton", x.id(), "nom", x.remplir(x.nom(), x.utilisations(), x.utilisations(),
                                    ObjetsBatons.multiplicateur(x.multiplicateur())), "multiplicateur", ObjetsBatons.multiplicateur(x.multiplicateur()),
                            "utilisations", String.valueOf(x.utilisations()), "materiau", x.materiau().name());
                }
                List<String> autres = b.conteneursEnregistres();
                t().envoyer(s, "admin.baton.conteneurs", "plugins", autres.isEmpty() ? t().texte("admin.baton.aucun-plugin") : String.join(", ", autres));
            }
            case "give", "donner" -> {
                if (a.length < 4) {
                    t().envoyer(s, "admin.baton.usage");
                    return;
                }
                Player cible = Bukkit.getPlayerExact(a[2]);
                if (cible == null) {
                    t().envoyer(s, "admin.baton.hors-ligne", "joueur", a[2]);
                    return;
                }
                Baton x = b.objets().config().baton(a[3]);
                if (x == null) {
                    t().envoyer(s, "admin.baton.inconnu", "baton", a[3]);
                    return;
                }
                int quantite = 1;
                int utilisations = x.utilisations();
                try {
                    if (a.length >= 5) {
                        quantite = Integer.parseInt(a[4]);
                    }
                    if (a.length >= 6) {
                        utilisations = Integer.parseInt(a[5]);
                    }
                } catch (NumberFormatException e) {
                    t().envoyer(s, "admin.baton.nombre", "texte", a.length >= 6 ? a[4] + " " + a[5] : a[4]);
                    return;
                }
                if (quantite < 1 || quantite > 64 || utilisations < 1) {
                    t().envoyer(s, "admin.baton.nombre", "texte", quantite + " " + utilisations);
                    return;
                }
                b.donner(cible, x, quantite, utilisations);
                t().envoyer(s, "admin.baton.donne", "quantite", String.valueOf(quantite), "baton", x.id(), "joueur", cible.getName(),
                        "utilisations", String.valueOf(utilisations));
            }
            default -> t().envoyer(s, "admin.baton.usage");
        }
    }

    private static int jours(String[] a, int i, int defaut, int max) {
        if (a.length <= i) {
            return defaut;
        }
        try {
            return Math.clamp(Integer.parseInt(a[i]), 1, max);
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    private void journal(CommandSender s, String[] a) {
        if (a.length < 2) {
            t().envoyer(s, "admin.journal.usage");
            return;
        }
        OfflinePlayer cible = joueur(a[1]);
        if (cible == null) {
            t().envoyer(s, "commun.joueur-inconnu", "joueur", a[1]);
            return;
        }
        Reglages r = plugin.reglages();
        int jours = jours(a, 2, 7, r.retentionJournalJours);
        String nom = cible.getName() == null ? a[1] : cible.getName();
        long depuis = System.currentTimeMillis() - jours * 86_400_000L;
        plugin.journal().demander(b -> b.journal(cible.getUniqueId(), depuis, 30)).whenComplete((lignes, err) -> {
            if (err != null) {
                t().envoyer(s, "admin.base-absente");
                return;
            }
            if (lignes.isEmpty()) {
                t().envoyer(s, "admin.journal.vide", "joueur", nom);
                return;
            }
            t().envoyer(s, "admin.journal.titre", "joueur", nom, "jours", String.valueOf(jours), "nombre", String.valueOf(lignes.size()));
            for (Base.Ligne l : lignes) {
                Material m = Material.matchMaterial(l.materiau());
                t().envoyer(s, "admin.journal.ligne", "date", DATE.format(Instant.ofEpochMilli(l.quand()).atZone(r.fuseau)),
                        "type", t().texte("admin.journal." + l.type()), "canal", l.canal(), "quantite", Montants.nombre(l.quantite()),
                        "objet", m == null ? l.materiau() : plugin.noms().francais(m), "montant", Montants.nombre(l.montant()),
                        "article", l.article());
            }
        });
    }

    private void stats(CommandSender s, String[] a) {
        Reglages r = plugin.reglages();
        int jours = jours(a, 1, 7, r.retentionJours);
        LocalDate depuis = LocalDate.now(r.fuseau).minusDays(jours - 1L);
        plugin.journal().demander(b -> Map.entry(b.canaux(depuis), b.articles(depuis, 10))).whenComplete((res, err) -> {
            if (err != null) {
                t().envoyer(s, "admin.base-absente");
            } else {
                t().envoyer(s, "admin.stats.titre", "jours", String.valueOf(jours));
                for (Base.TotalCanal c : res.getKey()) {
                    t().envoyer(s, "admin.stats.canal", "canal", c.canal(), "vente-quantite", Montants.nombre(c.venteQuantite()),
                            "vente-montant", Montants.nombre(c.venteMontant()), "achat-quantite", Montants.nombre(c.achatQuantite()),
                            "achat-montant", Montants.nombre(c.achatMontant()), "joueurs", String.valueOf(c.joueurs()));
                }
                int rang = 1;
                for (Base.TotalArticle x : res.getValue()) {
                    t().envoyer(s, "admin.stats.article", "rang", String.valueOf(rang++), "objet", nomArticle(x.article()),
                            "quantite", Montants.nombre(x.quantite()), "montant", Montants.nombre(x.montant()));
                }
            }
            couts(s);
        });
    }

    private void couts(CommandSender s) {
        long[] m = plugin.ventes().medianes();
        long np = plugin.apiInterne().prixNombre.sum();
        String tout = m == null ? "-" : Montants.nombre(Math.round(m[0] / 10.0) / 100.0);
        String argent = m == null ? "-" : Montants.nombre(Math.round(m[1] / 10.0) / 100.0);
        String prix = np == 0 ? "-" : String.valueOf(Math.round(plugin.apiInterne().prixNanos.sum() / (double) np));
        t().envoyer(s, "admin.stats.couts", "tout", tout, "argent", argent, "nombre", m == null ? "0" : String.valueOf(m[2]), "prix", prix);
        long[] b = plugin.batons().mediane();
        if (b != null) {
            t().envoyer(s, "admin.stats.couts-baton", "baton", Montants.nombre(Math.round(b[0] / 10_000.0) / 100.0),
                    "nombre", String.valueOf(b[1]));
        }
    }

    private String nomArticle(String cle) {
        Article a = plugin.prix().etat().catalogue.article(cle);
        if (a != null) {
            return plugin.actions().nom(a);
        }
        int i = cle.indexOf(':');
        Material m = Material.matchMaterial(i < 0 ? cle : cle.substring(i + 1));
        return m == null ? cle : plugin.noms().francais(m);
    }

    private void marche(CommandSender s, String[] a) {
        Reglages r = plugin.reglages();
        if (!r.marcheActif) {
            t().envoyer(s, "admin.marche.coupe");
            return;
        }
        EtatPrix etat = plugin.prix().etat();
        CoursMarche cours = plugin.cours();
        if (a.length >= 2) {
            Article art = etat.catalogue.article(a[1]);
            if (art == null) {
                t().envoyer(s, "admin.marche.inconnu", "article", a[1]);
                return;
            }
            if (!EtatPrix.suitLeMarche(art, r.marcheExclusCategories, r.marcheExclusArticles)) {
                t().envoyer(s, "admin.marche.hors-marche", "article", art.cle);
                return;
            }
            CoursMarche.Detail d = cours.detail(art.cle);
            t().envoyer(s, "admin.marche.detail", "article", art.cle, "objet", plugin.actions().nom(art), "cours", Placeholders.cours(etat.indice(art)),
                    "cible", d == null ? "-" : Placeholders.cours(d.cible()), "vendeurs-recents", d == null ? "-" : Montants.nombre(d.recents()),
                    "vendeurs-reference", d == null ? "-" : Montants.nombre(d.reference()),
                    "maj", cours.maj() == 0 ? t().texte("admin.marche.jamais") : DATE.format(Instant.ofEpochMilli(cours.maj()).atZone(r.fuseau)));
            return;
        }
        List<Article> l = new ArrayList<>();
        for (Article art : etat.catalogue.articles()) {
            if (art.vendable() && Math.abs(etat.indice(art) - 1) > 1e-4) {
                l.add(art);
            }
        }
        l.sort(Comparator.comparingDouble((Article x) -> Math.abs(etat.indice(x) - 1)).reversed());
        List<Article> montres = l.size() > 10 ? l.subList(0, 10) : l;
        t().envoyer(s, "admin.marche.titre", "nombre", String.valueOf(montres.size()));
        for (Article art : montres) {
            CoursMarche.Detail d = cours.detail(art.cle);
            t().envoyer(s, "admin.marche.ligne", "article", art.cle, "objet", plugin.actions().nom(art), "cours", Placeholders.cours(etat.indice(art)),
                    "vendeurs-recents", d == null ? "-" : Montants.nombre(d.recents()), "vendeurs-reference", d == null ? "-" : Montants.nombre(d.reference()));
        }
    }

    private void prix(CommandSender s, String[] a) {
        if (a.length < 2) {
            t().envoyer(s, "admin.prix.usage");
            return;
        }
        Player p = s instanceof Player j ? j : null;
        EtatPrix etat = plugin.prix().etat();
        Catalogue c = etat.catalogue;
        Article vente;
        Article achat;
        String objet;
        if (a[1].equalsIgnoreCase("main") && p != null) {
            ItemStack main = p.getInventory().getItemInMainHand();
            vente = c.pourVente(main, p);
            achat = c.pourAchat(main, p);
            objet = main.isEmpty() ? "-" : plugin.noms().francais(main.getType());
        } else {
            Material m = Material.matchMaterial(a[1]);
            if (m == null) {
                t().envoyer(s, "admin.prix.introuvable", "objet", a[1]);
                return;
            }
            vente = c.premierVendable(m);
            achat = c.premierAchetable(m);
            objet = plugin.noms().francais(m);
        }
        if (vente == null && achat == null) {
            t().envoyer(s, "admin.prix.introuvable", "objet", objet);
            return;
        }
        MoteurPrix moteur = plugin.prix();
        double[] mods = moteur.modificateurs(p);
        Article art = vente != null ? vente : achat;
        t().envoyer(s, "admin.prix.titre", "objet", objet, "article", art.cle);
        if (vente != null) {
            t().envoyer(s, "admin.prix.vente", "base", Montants.nombre(vente.vente), "modificateur", Placeholders.cours(mods[1]),
                    "evenement", Placeholders.cours(etat.evenementVente(vente)), "cours", Placeholders.cours(etat.marcheVente(vente)),
                    "unite", Montants.nombre(moteur.vente(etat, vente, mods)));
        } else {
            t().envoyer(s, "admin.prix.non", "sens", t().texte("admin.prix.sens-vente"));
        }
        if (achat != null) {
            t().envoyer(s, "admin.prix.achat", "base", Montants.nombre(achat.achat), "modificateur", Placeholders.cours(mods[0]),
                    "evenement", Placeholders.cours(etat.evenementAchat(achat)), "cours", Placeholders.cours(etat.marcheAchat(achat)),
                    "unite", Montants.nombre(moteur.achat(etat, achat, mods)));
        } else {
            t().envoyer(s, "admin.prix.non", "sens", t().texte("admin.prix.sens-achat"));
        }
    }

    private void evenement(CommandSender s, String[] a) {
        Evenements ev = plugin.fichiers().evenements();
        String action = a.length >= 2 ? a[1].toLowerCase(Locale.ROOT) : "";
        Reglages r = plugin.reglages();
        switch (action) {
            case "list", "liste" -> {
                if (ev.liste().isEmpty()) {
                    t().envoyer(s, "admin.evenement.aucun");
                    return;
                }
                long maintenant = System.currentTimeMillis();
                Map<String, Evenements.Forcage> f = plugin.forcages().etat();
                for (Evenements.EvenementPrix e : ev.liste()) {
                    boolean actif = Evenements.actif(e, f, maintenant);
                    Evenements.Forcage fo = f.get(e.id());
                    long fin = fo != null && fo.marche() && fo.jusqua() > 0 ? fo.jusqua() : Evenements.finEnCours(e, maintenant);
                    long[] periode = actif ? null : Evenements.fenetre(e, maintenant);
                    String etat = !actif ? periode != null && periode[0] > maintenant
                            ? t().texte("admin.evenement.prochain", "debut", DATE.format(Instant.ofEpochMilli(periode[0]).atZone(r.fuseau)))
                            : t().texte("admin.evenement.inactif") : fin > 0
                            ? t().texte("admin.evenement.actif-jusqua", "jusqua", DATE.format(Instant.ofEpochMilli(fin).atZone(r.fuseau)))
                            : t().texte("admin.evenement.actif");
                    t().envoyer(s, "admin.evenement.ligne", "id", e.id(), "nom", e.nom(), "etat", etat,
                            "achat", Evenements.EvenementPrix.pourcent(e.achat()), "vente", Evenements.EvenementPrix.pourcent(e.vente()));
                }
            }
            case "start", "stop" -> {
                if (a.length < 3) {
                    t().envoyer(s, "admin.evenement.usage");
                    return;
                }
                Evenements.EvenementPrix e = ev.evenement(a[2]);
                if (e == null) {
                    t().envoyer(s, "admin.evenement.inconnu", "id", a[2]);
                    return;
                }
                if (action.equals("stop")) {
                    plugin.forcer(e, false, 0);
                    t().envoyer(s, "admin.evenement.arrete", "id", e.id(), "nom", e.nom());
                    return;
                }
                long duree = 0;
                if (a.length >= 4) {
                    duree = duree(a[3]);
                    if (duree <= 0) {
                        t().envoyer(s, "admin.evenement.duree-invalide", "duree", a[3]);
                        return;
                    }
                }
                plugin.forcer(e, true, duree);
                String jusqua = duree <= 0 ? "" : t().texte("admin.evenement.jusqua", "date",
                        DATE.format(Instant.ofEpochMilli(System.currentTimeMillis() + duree).atZone(r.fuseau)));
                t().envoyer(s, "admin.evenement.lance", "id", e.id(), "nom", e.nom(), "jusqua", jusqua);
            }
            case "bilan" -> {
                if (a.length < 3) {
                    t().envoyer(s, "admin.evenement.usage");
                    return;
                }
                Evenements.EvenementPrix e = ev.evenement(a[2]);
                if (e == null) {
                    t().envoyer(s, "admin.evenement.inconnu", "id", a[2]);
                    return;
                }
                if (!plugin.prix().etat().actifs.contains(e)) {
                    t().envoyer(s, "admin.evenement.bilan-inactif", "nom", e.nom());
                    return;
                }
                java.util.List<org.Cry_Legende.sHShop.donnees.Primes.Ligne> lignes = plugin.primes().bilan(plugin.periode(e));
                double total = 0;
                int auPlafond = 0;
                for (org.Cry_Legende.sHShop.donnees.Primes.Ligne l : lignes) {
                    total += l.bonus();
                    if (e.plafonne() && l.bonus() >= e.plafond() - 0.004) {
                        auPlafond++;
                    }
                }
                t().envoyer(s, "admin.evenement.bilan", "nom", e.nom(), "joueurs", String.valueOf(lignes.size()),
                        "total", Montants.nombre(total), "plafond", e.plafonne() ? Montants.nombre(e.plafond()) : "-",
                        "au-plafond", String.valueOf(auPlafond));
                for (int i = 0; i < Math.min(10, lignes.size()); i++) {
                    org.Cry_Legende.sHShop.donnees.Primes.Ligne l = lignes.get(i);
                    t().envoyer(s, "admin.evenement.bilan-ligne", "rang", String.valueOf(i + 1),
                            "joueur", NomsJoueurs.nom(Bukkit.getOfflinePlayer(l.joueur())), "bonus", Montants.nombre(l.bonus()));
                }
            }
            default -> t().envoyer(s, "admin.evenement.usage");
        }
    }

    /** « 30m », « 2h », « 1j » (ou « 1d »), « 45s » ; un nombre seul compte en minutes. 0 si illisible ou démesurée. */
    static long duree(String texte) {
        String t = texte.strip().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) {
            return 0;
        }
        char u = t.charAt(t.length() - 1);
        long facteur = switch (u) {
            case 's' -> 1_000L;
            case 'm' -> 60_000L;
            case 'h' -> 3_600_000L;
            case 'j', 'd' -> 86_400_000L;
            default -> 0L;
        };
        String nombre = facteur == 0 ? t : t.substring(0, t.length() - 1);
        try {
            long ms = Math.multiplyExact(Long.parseLong(nombre), facteur == 0 ? 60_000L : facteur);
            return ms <= 0 || ms > DUREE_MAX ? 0 : ms;
        } catch (NumberFormatException | ArithmeticException e) {
            return 0;
        }
    }

    private void top(CommandSender s) {
        List<Classement.Entree> top = plugin.classement().top(plugin.reglages().classementTaille);
        if (top.isEmpty()) {
            t().envoyer(s, "admin.top.vide");
            return;
        }
        t().envoyer(s, "admin.top.titre", "nombre", String.valueOf(top.size()));
        int rang = 1;
        for (Classement.Entree e : top) {
            t().envoyer(s, "admin.top.ligne", "rang", String.valueOf(rang++), "objet", plugin.noms().francais(e.materiau()),
                    "article", e.cle(), "quantite", Montants.nombre(e.quantite()), "montant", Montants.nombre(e.montant()));
        }
    }

    // ------------------------------------------------------------------ complétion

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String alias, @NotNull String[] a) {
        String nom = c.getName().toLowerCase(Locale.ROOT);
        List<String> choix = new ArrayList<>();
        if (nom.equals("shop") && a.length == 1 && s.hasPermission("shshop.use")) {
            for (Categorie cat : plugin.prix().etat().catalogue.categories().values()) {
                if (cat.autorise(s)) {
                    choix.add(cat.id);
                }
            }
        } else if (nom.equals("shop") && a.length == 2 && s.hasPermission("shshop.use")) {
            Categorie cat = plugin.prix().etat().catalogue.categorie(a[0]);
            for (int page = 1; cat != null && cat.pages > 1 && cat.autorise(s) && page <= cat.pages; page++) {
                choix.add(String.valueOf(page));
            }
        } else if ((nom.equals("vendre") || nom.equals("sell")) && a.length == 1) {
            for (String x : VENDRE) {
                if (s.hasPermission("shshop.vendre." + x)) {
                    choix.add(x);
                }
            }
        } else if (nom.equals("rachat") && a.length == 1 && s.hasPermission("shshop.admin.rachat")) {
            Bukkit.getOnlinePlayers().forEach(p -> choix.add(p.getName()));
        } else if (nom.equals("shshop")) {
            if (a.length == 1) {
                ADMIN.stream().filter(x -> s.hasPermission("shshop.admin." + x)).forEach(choix::add);
            } else if (a.length == 2 && a[0].equalsIgnoreCase("journal") && s.hasPermission("shshop.admin.journal")) {
                Bukkit.getOnlinePlayers().forEach(p -> choix.add(p.getName()));
            } else if (a.length == 2 && a[0].equalsIgnoreCase("evenement") && s.hasPermission("shshop.admin.evenement")) {
                choix.addAll(List.of("list", "start", "stop", "bilan"));
            } else if (a.length == 3 && a[0].equalsIgnoreCase("evenement") && s.hasPermission("shshop.admin.evenement")) {
                if (List.of("start", "stop", "bilan").contains(a[1].toLowerCase(Locale.ROOT))) {
                    plugin.fichiers().evenements().liste().forEach(e -> choix.add(e.id()));
                }
            } else if (a.length == 4 && a[0].equalsIgnoreCase("evenement") && a[1].equalsIgnoreCase("start")
                    && s.hasPermission("shshop.admin.evenement")) {
                choix.addAll(List.of("30m", "2h", "1j"));
            } else if ((a.length == 3 && a[0].equalsIgnoreCase("journal") && s.hasPermission("shshop.admin.journal"))
                    || (a.length == 2 && a[0].equalsIgnoreCase("stats") && s.hasPermission("shshop.admin.stats"))) {
                choix.addAll(List.of("1", "7", "30"));
            } else if (a.length == 2 && a[0].equalsIgnoreCase("marche") && s.hasPermission("shshop.admin.marche")) {
                plugin.prix().etat().catalogue.articles().forEach(x -> choix.add(x.cle));
            } else if (a.length == 2 && a[0].equalsIgnoreCase("baton") && s.hasPermission("shshop.admin.baton")) {
                choix.addAll(List.of("list", "give"));
            } else if (a.length == 3 && a[0].equalsIgnoreCase("baton") && a[1].equalsIgnoreCase("give") && s.hasPermission("shshop.admin.baton")) {
                Bukkit.getOnlinePlayers().forEach(p -> choix.add(p.getName()));
            } else if (a.length == 4 && a[0].equalsIgnoreCase("baton") && a[1].equalsIgnoreCase("give") && s.hasPermission("shshop.admin.baton")) {
                plugin.batons().objets().config().tous().forEach(x -> choix.add(x.id()));
            } else if (a.length == 2 && a[0].equalsIgnoreCase("prix") && s.hasPermission("shshop.admin.prix")) {
                choix.add("main");
                plugin.prix().etat().catalogue.articles().forEach(x -> choix.add(x.materiau.name().toLowerCase(Locale.ROOT)));
            }
        }
        String debut = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        return choix.stream().distinct().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(debut)).limit(100).toList();
    }
}
