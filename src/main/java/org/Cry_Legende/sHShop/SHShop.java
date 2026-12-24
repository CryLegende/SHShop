package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.api.Acces;
import org.Cry_Legende.sHShop.api.SHShopAPI;
import org.Cry_Legende.sHShop.batons.Batons;
import org.Cry_Legende.sHShop.boutique.Achats;
import org.Cry_Legende.sHShop.boutique.Actions;
import org.Cry_Legende.sHShop.boutique.Economie;
import org.Cry_Legende.sHShop.boutique.LienPages;
import org.Cry_Legende.sHShop.boutique.Pages;
import org.Cry_Legende.sHShop.boutique.Ventes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.CalculMarche;
import org.Cry_Legende.sHShop.donnees.Classement;
import org.Cry_Legende.sHShop.donnees.CompteurVentes;
import org.Cry_Legende.sHShop.donnees.CoursMarche;
import org.Cry_Legende.sHShop.donnees.Forcages;
import org.Cry_Legende.sHShop.donnees.Primes;
import org.Cry_Legende.sHShop.boutique.Bonus;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.Rachats;
import org.Cry_Legende.sHShop.donnees.TotauxJour;
import org.Cry_Legende.sHShop.menus.Menus;
import org.Cry_Legende.sHShop.menus.Saisies;
import org.Cry_Legende.sHShop.noms.FichiersDuJeu;
import org.Cry_Legende.sHShop.noms.Noms;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.Cry_Legende.socle.DialogBlindness;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class SHShop extends JavaPlugin implements Listener {

    private volatile Fichiers fichiers;
    private MoteurPrix prix;
    private final Economie economie = new Economie();
    private volatile Pages pages = Pages.AUCUNE;
    private final Noms noms = new Noms();
    private TotauxJour totaux;
    private CompteurVentes compteur;
    private Classement classement;
    private Rachats rachats;
    private CoursMarche cours;
    private Forcages forcages;
    private Primes primes;
    private Bonus bonus;
    private JetonsEvenement jetons;
    private Journal journal;
    private CalculMarche calcul;
    private Ventes ventes;
    private Achats achats;
    private Actions actions;
    private Menus menus;
    private Saisies saisies;
    private DialogBlindness aveuglement;
    private ApiShop api;
    private Batons batons;
    private Placeholders placeholders;
    private volatile boolean papi;
    private Object expansion;
    private volatile long prochainEvenement = Long.MAX_VALUE;
    /** Évènements de prix actifs au dernier calcul (null avant le premier : rien n'est lancé au démarrage). */
    private java.util.Set<String> evenementsActifs;

    @Override
    public void onEnable() {
        declarerPermissions();
        exemples();
        try {
            fichiers = Fichiers.lire(this, true);
        } catch (Fichiers.Erreur e) {
            getLogger().severe(e.fichier + " illisible, plugin désactivé : " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        avertir(fichiers.avertissements());
        Reglages r = fichiers.reglages();
        preparerNoms();

        File donnees = new File(getDataFolder(), "donnees");
        File reprise = new File(getDataFolder(), "reprise");
        totaux = new TotauxJour(r.fuseau);
        compteur = new CompteurVentes(donnees, getLogger());
        classement = new Classement(donnees, getLogger());
        rachats = new Rachats(donnees, getLogger());
        cours = new CoursMarche(donnees, getLogger());
        forcages = new Forcages(donnees, getLogger());
        primes = new Primes(donnees, getLogger());
        bonus = new Bonus(this);
        jetons = new JetonsEvenement(this);
        compteur.charger();
        classement.charger();
        rachats.regler(r.rachatMinutes, r.rachatEntrees, r.rachatIgnores);
        rachats.charger();
        cours.charger();
        forcages.charger();
        primes.charger();
        reprises(reprise);

        prix = new MoteurPrix(construireEtat(fichiers, System.currentTimeMillis()));
        prix.regler(r.modificateurs, r.venteSousAchat, r.achatGratuit);
        ventes = new Ventes(this);
        achats = new Achats(this);
        placeholders = new Placeholders(this);

        journal = new Journal(getLogger(), r.base, r.baseActive);
        calcul = new CalculMarche(getLogger(), () -> fichiers.reglages(), () -> prix.etat(), cours, this::reconstruirePrix);
        journal.demarrer(r.ecritureSecondes, base -> {
            LocalDate aujourdhui = LocalDate.now(totaux.fuseau());
            totaux.reprendre(base.totauxDuJour(aujourdhui), aujourdhui.toEpochDay());
            boolean repris = calcul.reprendre(base, new File(reprise, "marche.csv"));
            long periode = fichiers.reglages().marcheRecalculMinutes * 60_000L;
            if (repris || System.currentTimeMillis() - cours.maj() >= periode) {
                calcul.recalculer(base);
            }
        });
        int minutes = r.marcheRecalculMinutes;
        journal.planifierAvecBase("Cours du marché", calcul::recalculer, minutes, minutes, TimeUnit.MINUTES);
        journal.planifierAvecBase("Purge de la base", base -> {
            Reglages rg = fichiers.reglages();
            int n = base.purger(LocalDate.now(rg.fuseau).minusDays(rg.retentionJours),
                    System.currentTimeMillis() - rg.retentionJournalJours * 86_400_000L);
            if (n > 0) {
                getLogger().info("Base : " + n + " ligne(s) anciennes effacées.");
            }
        }, 10, 360, TimeUnit.MINUTES);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(economie, this);
        pm.registerEvents(this, this);
        liens();

        api = new ApiShop(this);
        getServer().getServicesManager().register(SHShopAPI.class, api, this, ServicePriority.Normal);
        Acces.definir(api);
        batons = new Batons(this, fichiers.batons());

        getServer().getScheduler().runTaskTimerAsynchronously(this, this::surveillerEvenements, 200L, 200L);
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            compteur.sauvegarder();
            classement.sauvegarder();
            totaux.nettoyer();
        }, 6000L, 6000L);
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            rachats.purger();
            rachats.sauvegarder();
            primes.sauvegarder();
        }, 600L, 600L);

        actions = new Actions(this);
        menus = new Menus(this);
        aveuglement = new DialogBlindness(this, r.aveugler);
        saisies = new Saisies(this, menus, aveuglement);
        pm.registerEvents(menus, this);
        pm.registerEvents(saisies, this);
        Commandes commandes = new Commandes(this, menus);
        for (String nom : List.of("shop", "vendre", "sell", "rachat", "shshop")) {
            PluginCommand c = Objects.requireNonNull(getCommand(nom));
            c.setExecutor(commandes);
            c.setTabCompleter(commandes);
        }
        Command sell = getServer().getCommandMap().getCommand("sell");
        if (!(sell instanceof PluginCommand pc) || pc.getPlugin() != this) {
            getLogger().warning("/sell est pris par un autre plugin : seul /vendre ouvre la boutique.");
        }
        getServer().getScheduler().runTaskTimer(this, menus::rafraichirRachats, 20L, 20L);
        getLogger().info(fichiers.catalogue().categories().size() + " catégorie(s), " + fichiers.catalogue().articles().size()
                + " article(s), " + fichiers.evenements().liste().size() + " évènement(s) de prix, " + fichiers.batons().tous().size()
                + " bâton(s) de vente.");
    }

    @Override
    public void onDisable() {
        if (batons != null) {
            batons.arreter();
        }
        if (api != null) {
            api.arreter();
        }
        if (menus != null) {
            menus.fermerTout();
        }
        if (saisies != null) {
            saisies.vider();
        }
        if (aveuglement != null) {
            aveuglement.shutdown();
        }
        if (journal != null) {
            journal.arreter();
        }
        if (compteur != null) {
            compteur.sauvegarder();
            classement.sauvegarder();
            rachats.sauvegarder();
            forcages.sauvegarder();
            primes.sauvegarder();
        }
        if (api != null) {
            getServer().getServicesManager().unregister(SHShopAPI.class, api);
            Acces.definir(null);
        }
        if (expansion != null) {
            try {
                LienPapi.retirer(expansion);
            } catch (RuntimeException | LinkageError ignored) {
                // PlaceholderAPI déjà parti
            }
        }
    }

    /** Premier démarrage : les catégories d'exemple du jar. */
    private void exemples() {
        File dossier = new File(getDataFolder(), "categories");
        if (!dossier.exists()) {
            for (String f : List.of("blocs.yml", "agriculture.yml")) {
                saveResource("categories/" + f, false);
            }
        }
    }

    /** Noms des objets : copies du jar au premier démarrage, refaits en arrière-plan quand la version du jeu change. */
    private void preparerNoms() {
        try {
            FichiersDuJeu.preparer(this);
        } catch (Exception e) {
            getLogger().log(Level.WARNING, "Noms des objets non préparés : " + e.getMessage());
        }
        noms.charger(this);
        if (FichiersDuJeu.aRefaire(this)) {
            String version = FichiersDuJeu.versionDuServeur();
            getServer().getScheduler().runTaskAsynchronously(this, () -> {
                try {
                    FichiersDuJeu.refaire(this);
                    noms.charger(this);
                    getLogger().info("Noms des objets refaits pour " + version + ".");
                } catch (Exception e) {
                    getLogger().warning("Noms des objets non refaits pour " + version + " (" + e.getMessage() + "), nouvel essai au prochain démarrage.");
                }
            });
        }
    }

    /** Reprises uniques de reprise/ (compteur de ventes, classement). */
    private void reprises(File dossier) {
        int v = compteur.reprendre(new File(dossier, "ventes.yml"));
        if (v >= 0) {
            getLogger().info("Compteur de ventes : " + v + " joueur(s) repris de reprise/ventes.yml.");
        }
        int t = classement.reprendre(new File(dossier, "top.yml"), m -> {
            Article a = fichiers.catalogue().premierVendable(m);
            return a == null ? null : a.cle;
        });
        if (t >= 0) {
            getLogger().info("Classement : " + t + " objet(s) repris de reprise/top.yml.");
        }
    }

    private EtatPrix construireEtat(Fichiers f, long maintenant) {
        Reglages r = f.reglages();
        List<Evenements.EvenementPrix> actifs = f.evenements().actifs(forcages.etat(), maintenant);
        prochainEvenement = f.evenements().prochainChangement(forcages.etat(), maintenant);
        boolean connus = f.evenements() != Evenements.INCONNUS;
        if (connus) {
            transitions(f.evenements(), actifs, maintenant);
        }
        java.util.Map<String, String> periodes = new java.util.HashMap<>();
        for (Evenements.EvenementPrix e : actifs) {
            periodes.put(e.id(), calculerPeriode(e, maintenant));
        }
        if (primes != null && connus) {
            primes.garder(periodes.values());
        }
        return EtatPrix.construire(f.catalogue(), actifs, cours.indices(), r.marcheActif, r.marcheAchat, r.marcheVente,
                r.marcheExclusCategories, r.marcheExclusArticles, periodes);
    }

    /**
     * Lance les commandes de début des évènements qui viennent de commencer et celles de fin de ceux qui viennent de
     * finir (dates, répétition ou commande du staff). Le premier calcul, au démarrage, ne lance rien.
     */
    private void transitions(Evenements ev, List<Evenements.EvenementPrix> actifs, long maintenant) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Evenements.EvenementPrix e : actifs) {
            ids.add(e.id());
        }
        java.util.Set<String> avant = evenementsActifs;
        evenementsActifs = ids;
        if (avant == null) {
            return;
        }
        List<String> aLancer = new java.util.ArrayList<>();
        for (Evenements.EvenementPrix e : actifs) {
            if (!avant.contains(e.id())) {
                aLancer.addAll(remplir(e.commandesDebut(), e, maintenant));
            }
        }
        for (String id : avant) {
            Evenements.EvenementPrix e = ev.evenement(id);
            if (e != null && !ids.contains(id)) {
                aLancer.addAll(remplir(e.commandesFin(), e, maintenant));
            }
        }
        if (!aLancer.isEmpty()) {
            getServer().getScheduler().runTask(this, () -> {
                for (String c : aLancer) {
                    try {
                        getServer().dispatchCommand(getServer().getConsoleSender(), c);
                    } catch (Exception ex) {
                        getLogger().warning("Évènement de prix : commande « " + c + " » en erreur (" + ex.getMessage() + ")");
                    }
                }
            });
        }
    }

    /** {nom}, {achat}, {vente} et {fin} (fin de la période en cours, « 21/12 00:00 », vide sans fin connue). */
    private List<String> remplir(List<String> commandes, Evenements.EvenementPrix e, long maintenant) {
        if (commandes.isEmpty()) {
            return List.of();
        }
        long fin = finEvenement(e, maintenant);
        String finTexte = fin > 0 ? java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm")
                .format(java.time.Instant.ofEpochMilli(fin).atZone(fichiers.reglages().fuseau)) : "";
        List<String> out = new java.util.ArrayList<>();
        for (String c : commandes) {
            out.add(c.replace("{nom}", e.nom()).replace("{achat}", Evenements.EvenementPrix.pourcent(e.achat()))
                    .replace("{vente}", Evenements.EvenementPrix.pourcent(e.vente())).replace("{fin}", finTexte));
        }
        return out;
    }

    /** Fin de la période en cours d'un évènement actif (lancement à la main ou dates), ou 0 sans fin connue. */
    public long finEvenement(Evenements.EvenementPrix e, long maintenant) {
        Evenements.Forcage fo = forcages.etat().get(e.id());
        return fo != null && fo.marche() && fo.jusqua() > 0 ? fo.jusqua() : Evenements.finEnCours(e, maintenant);
    }

    /** Clé de la période en cours d'un évènement actif, telle que l'état des prix en place l'a figée. */
    public String periode(Evenements.EvenementPrix e) {
        return prix.etat().periode(e);
    }

    /**
     * Clé de la période d'un évènement actif (plafond des bonus) : la période datée en cours (un lancement à la main
     * pendant elle la garde : pas de nouveau plafond), sinon « lancé à la main » (prolonger ne remet rien à zéro). La
     * suivante repart de zéro : la clé d'une période finie est oubliée quand l'évènement s'arrête.
     */
    private String calculerPeriode(Evenements.EvenementPrix e, long maintenant) {
        long[] p = Evenements.fenetre(e, maintenant);
        if (p != null && maintenant >= p[0] && maintenant < p[1]) {
            return e.id() + "@" + p[0];
        }
        Evenements.Forcage fo = forcages.etat().get(e.id());
        if (fo != null && fo.marche()) {
            return e.id() + "@main";
        }
        return e.id();
    }

    /** Refait l'état des prix (catalogue, évènements actifs, cours) et le remplace d'un bloc. */
    public synchronized void reconstruirePrix() {
        prix.publier(construireEtat(fichiers, System.currentTimeMillis()));
    }

    /** Toutes les 10 s : un évènement daté commence ou finit, un forçage expire. */
    private void surveillerEvenements() {
        long maintenant = System.currentTimeMillis();
        if (maintenant < prochainEvenement) {
            return;
        }
        Evenements e = fichiers.evenements();
        if (e != Evenements.INCONNUS && forcages.garder(f -> e.nettoyer(f, maintenant))) {
            forcages.sauvegarder();
        }
        reconstruirePrix();
    }

    /** Lance (marche) ou arrête un évènement à la main, pour {@code dureeMs} (0 = sans fin). */
    public void forcer(Evenements.EvenementPrix e, boolean marche, long dureeMs) {
        long maintenant = System.currentTimeMillis();
        Evenements.Forcage f;
        if (marche) {
            f = new Evenements.Forcage(true, dureeMs > 0 ? maintenant + dureeMs : 0);
        } else if (Evenements.fenetre(e, maintenant) instanceof long[] p && p[1] != Long.MAX_VALUE) {
            // arrêté jusqu'à la fin de sa période en cours (ou de la prochaine, s'il revient), la suivante aura lieu
            f = new Evenements.Forcage(false, p[1]);
        } else if (e.date()) {
            f = new Evenements.Forcage(false, 0);
        } else {
            f = null;
        }
        forcages.definir(e.id(), f);
        getServer().getScheduler().runTaskAsynchronously(this, forcages::sauvegarder);
        reconstruirePrix();
    }

    void recharger(CommandSender s) {
        Fichiers avant = fichiers;
        Fichiers f;
        try {
            f = Fichiers.lire(this, false);
        } catch (Fichiers.Erreur e) {
            avant.textes().envoyer(s, "admin.reload-erreur", "fichier", e.fichier, "erreur", e.getMessage());
            return;
        }
        Reglages r = f.reglages();
        fichiers = f;
        prix.regler(r.modificateurs, r.venteSousAchat, r.achatGratuit);
        totaux.fuseau(r.fuseau);
        rachats.regler(r.rachatMinutes, r.rachatEntrees, r.rachatIgnores);
        reconstruirePrix();
        aveuglement.setEnabled(r.aveugler);
        batons.regler(f.batons());
        liens();
        avertir(f.avertissements());
        f.textes().envoyer(s, "admin.reload-ok", "categories", String.valueOf(f.catalogue().categories().size()),
                "articles", String.valueOf(f.catalogue().articles().size()), "evenements", String.valueOf(f.evenements().liste().size()),
                "batons", String.valueOf(f.batons().tous().size()),
                "avertissements", f.avertissements().isEmpty() ? "" : f.textes().texte("admin.reload-avertissements", "n",
                        String.valueOf(f.avertissements().size())));
        if (!memeSection(avant.reglages().base, r.base) || avant.reglages().baseActive != r.baseActive) {
            f.textes().envoyer(s, "admin.reload-redemarrage");
        }
    }

    private static boolean memeSection(ConfigurationSection a, ConfigurationSection b) {
        return a.getValues(true).equals(b.getValues(true));
    }

    private void avertir(List<String> avertissements) {
        for (String a : avertissements) {
            getLogger().warning(a);
        }
    }

    /** Les plugins facultatifs, revus quand un plugin démarre ou s'arrête. */
    private void liens() {
        PluginManager pm = getServer().getPluginManager();
        boolean p = pm.isPluginEnabled("PlaceholderAPI");
        if (p && expansion == null) {
            try {
                expansion = LienPapi.enregistrer(this, placeholders);
            } catch (RuntimeException | LinkageError e) {
                getLogger().warning("Placeholders %shshop_…% non enregistrés : " + e);
            }
        } else if (!p) {
            expansion = null;
        }
        papi = p;
        Pages lien = Pages.AUCUNE;
        if (pm.isPluginEnabled("SHInventoryPages")) {
            try {
                lien = LienPages.ouvrir();
            } catch (RuntimeException | LinkageError e) {
                getLogger().warning("SHInventoryPages présent mais son API ne répond pas : seul l'inventaire porté compte (" + e.getMessage() + ")");
            }
        }
        pages = lien;
    }

    @EventHandler
    public void pluginDemarre(PluginEnableEvent e) {
        if (e.getPlugin() != this) {
            liens();
        }
    }

    @EventHandler
    public void pluginArrete(PluginDisableEvent e) {
        if (e.getPlugin() != this) {
            Bukkit.getScheduler().runTask(this, this::liens);
        }
    }

    /** La clé de messages.yml qui dit pourquoi la boutique est fermée à ce joueur ici, ou null si elle est ouverte. */
    public String fermeture(Player p) {
        Reglages r = reglages();
        GameMode m = p.getGameMode();
        if (r.modesInterdits.contains(m)) {
            return "boutique.mode-interdit";
        }
        if (r.mondesInterdits.contains(p.getWorld().getName())) {
            return "boutique.monde-interdit";
        }
        return null;
    }

    /** Le barème en vigueur sur une vente : un message, jamais une retenue silencieuse. */
    public void annoncerBareme(Player p, Bareme.Tranche t) {
        if (t != null) {
            textes().envoyer(p, "vente.bareme", "seuil", Montants.nombre(t.aPartirDe()), "taux", Montants.nombre(t.taux() * 100));
        }
    }

    /**
     * Le joueur vient de toucher tout le bonus d'un évènement de prix : ses ventes (ou ses achats, pour un évènement qui
     * baisse l'achat) reviennent au prix normal. Dit au tick suivant, après le message de la vente ou de l'achat.
     */
    public void annoncerPlafond(Player p, Evenements.EvenementPrix e) {
        if (p == null || e == null) {
            return;
        }
        String cle = e.vente() > 1 + 1e-9 ? "vente.plafond-atteint" : "achat.plafond-atteint";
        p.getScheduler().run(this, t -> textes().envoyer(p, cle, "nom", e.nom(), "plafond", Montants.nombre(e.plafond())), null);
    }

    /** Texte du bonus d'une vente pour les messages ({prime}), vide sans bonus. */
    public String textePrime(double prime) {
        return prime > 0.004 ? textes().texte("vente.prime", "montant", Montants.nombre(prime)) : "";
    }

    /** Un premier chargement à chaud ne déclare pas les permissions de plugin.yml : elles le sont ici. */
    private void declarerPermissions() {
        PluginManager pm = getServer().getPluginManager();
        for (Permission p : getPluginMeta().getPermissions()) {
            if (pm.getPermission(p.getName()) == null) {
                pm.addPermission(p);
            }
        }
    }

    // ------------------------------------------------------------------ accès

    public Fichiers fichiers() {
        return fichiers;
    }

    public Reglages reglages() {
        return fichiers.reglages();
    }

    public Textes textes() {
        return fichiers.textes();
    }

    public MoteurPrix prix() {
        return prix;
    }

    public Economie economie() {
        return economie;
    }

    public Pages pages() {
        return pages;
    }

    public Noms noms() {
        return noms;
    }

    public TotauxJour totaux() {
        return totaux;
    }

    public CompteurVentes compteur() {
        return compteur;
    }

    public Classement classement() {
        return classement;
    }

    public Rachats rachats() {
        return rachats;
    }

    public CoursMarche cours() {
        return cours;
    }

    public Journal journal() {
        return journal;
    }

    public Ventes ventes() {
        return ventes;
    }

    public Achats achats() {
        return achats;
    }

    public Actions actions() {
        return actions;
    }

    public Menus menus() {
        return menus;
    }

    public Saisies saisies() {
        return saisies;
    }

    public Primes primes() {
        return primes;
    }

    public Bonus bonus() {
        return bonus;
    }

    public JetonsEvenement jetons() {
        return jetons;
    }

    public Forcages forcages() {
        return forcages;
    }

    public Placeholders placeholders() {
        return placeholders;
    }

    /** L'API de la boutique (prix, ventes déclarées) telle que les autres plugins la voient. */
    public SHShopAPI api() {
        return api;
    }

    ApiShop apiInterne() {
        return api;
    }

    /** Les bâtons de vente (null avant le démarrage). */
    public Batons batons() {
        return batons;
    }

    public boolean papi() {
        return papi;
    }

    public List<NamespacedKey> clesProtegees() {
        return reglages().clesProtegees;
    }

    /** Lance une tâche sur le fil du joueur (tout de suite si on y est déjà). */
    public void surFilDuJoueur(Player p, Runnable r) {
        if (Bukkit.isOwnedByCurrentRegion(p)) {
            r.run();
        } else {
            p.getScheduler().run(this, t -> r.run(), null);
        }
    }

}
