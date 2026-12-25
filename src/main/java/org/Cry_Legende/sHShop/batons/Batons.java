package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.socle.ConversionObjets;
import org.Cry_Legende.socle.Dons;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Son;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.api.SHShopAPI;
import org.Cry_Legende.sHShop.boutique.Economie;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.Cry_Legende.sHShop.api.SHShopVenteEvent;

/**
 * Les bâtons de vente : un clic droit avec un bâton sur un conteneur vend tout ce qui s'y vend à la boutique, au prix du
 * joueur, fois le multiplicateur du bâton, et use le bâton d'une utilisation (il casse à 0). Avec la confirmation, le
 * premier clic sur un conteneur montre le prix (le conteneur s'ouvre comme d'habitude) et un second clic sur le même
 * dans le délai vend.
 * <p>
 * Une vente : les piles qui se vendent sont retirées du conteneur pendant sa lecture (sous son verrou), déclarées à la
 * boutique (barème, journal, totaux, un lot par objet), puis UN paiement. Paiement refusé : la déclaration est annulée et
 * les piles reviennent dans le conteneur (ce qui n'y tient plus va au joueur). Jamais d'argent pour un objet resté dans
 * le conteneur, jamais d'objet perdu. Tout se passe sur le fil du joueur, pendant son clic.
 */
public final class Batons implements Listener {

    /** Canal des ventes au bâton dans le journal et les statistiques de la boutique. */
    public static final String CANAL = "baton";

    private record Confirmation(UUID monde, int x, int y, int z, long jusqua) {
        boolean pour(Block b, long maintenant) {
            return maintenant < jusqua && b.getX() == x && b.getY() == y && b.getZ() == z && b.getWorld().getUID().equals(monde);
        }
    }

    private final SHShop plugin;
    private final Conteneurs conteneurs;
    private final Protections protections;
    private final Map<UUID, Confirmation> confirmations = new ConcurrentHashMap<>();
    private final Map<UUID, Long> derniersClics = new ConcurrentHashMap<>();
    // coût des 64 dernières ventes au bâton (clic de vente : lecture, retrait, déclaration, paiement), en nanosecondes
    private final long[] couts = new long[64];
    private long nombreCouts;
    private volatile ObjetsBatons objets;
    private volatile Son sonReunion;
    private ConversionObjets conversion;
    /** Les bâtons en 3D, null sans SH3DItems. */
    private final LienObjets3D lien;

    public Batons(SHShop plugin, ConfigBatons config) {
        this.plugin = plugin;
        this.objets = new ObjetsBatons(plugin, config);
        this.sonReunion = config.sonReunion(plugin.getLogger());
        this.conteneurs = new Conteneurs(() -> objets.config().conteneurs, p -> plugin.textes().envoyer(p, "batons.ouvert"),
                plugin.getLogger());
        this.protections = new Protections(() -> objets.config().protections, plugin.getLogger());
        var pm = plugin.getServer().getPluginManager();
        pm.registerEvents(this, plugin);
        pm.registerEvents(conteneurs, plugin);
        pm.registerEvents(protections, plugin);
        convertir();
        this.lien = LienObjets3D.brancher(plugin, this);
    }

    /** Nouveau batons.yml (rechargement) : les bâtons en circulation suivent au prochain passage de la conversion. */
    public void regler(ConfigBatons config) {
        this.objets = new ObjetsBatons(plugin, config);
        this.sonReunion = config.sonReunion(plugin.getLogger());
        protections.oublier();
        convertir();
        if (lien != null) {
            lien.regler();
        }
    }

    public void arreter() {
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(conteneurs);
        HandlerList.unregisterAll(protections);
        if (conversion != null) {
            conversion.arreter();
            conversion = null;
        }
        confirmations.clear();
        derniersClics.clear();
    }

    /** Les bâtons d'un format plus ancien, ou d'une apparence que batons.yml a changée, deviennent le bâton actuel. */
    private void convertir() {
        if (conversion != null) {
            conversion.arreter();
        }
        conversion = new ConversionObjets(plugin, objets.config().materiaux, (objet, porteur) -> objets.refaire(objet));
    }

    public ObjetsBatons objets() {
        return objets;
    }

    /** Plugins qui ont enregistré un conteneur. */
    public List<String> conteneursEnregistres() {
        return conteneurs.plugins();
    }

    private Textes t() {
        return plugin.textes();
    }

    // ------------------------------------------------------------------ clic

    @EventHandler(priority = EventPriority.LOW)
    public void clic(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack objet = e.getItem();
        ObjetsBatons o = objets;
        if (objet == null || !o.config().materiaux.contains(objet.getType())) {
            return;
        }
        ObjetsBatons.Lu lu = o.lire(objet);
        EquipmentSlot main = e.getHand();
        Block bloc = e.getClickedBlock();
        if (lu == null || main == null || bloc == null) {
            return;
        }
        Player p = e.getPlayer();
        PlayerInventory inv = p.getInventory();
        if (main == EquipmentSlot.OFF_HAND && o.lire(inv.getItemInMainHand()) != null) {
            // le bâton de la main principale a déjà eu ce clic
            return;
        }
        if (lu.ancien()) {
            // un bâton d'un ancien format devient le bâton actuel dès qu'il sert, avec ses utilisations
            objet = o.creer(lu.baton(), lu.utilisations(), lu.maximum());
            objet.setAmount(Math.max(1, inv.getItem(main).getAmount()));
            inv.setItem(main, objet);
        }
        if (e.useInteractedBlock() == Event.Result.DENY || !p.hasPermission("shshop.baton")
                || plugin.reglages().modesInterdits.contains(p.getGameMode())) {
            return;
        }
        ConfigBatons c = o.config();
        if (c.mondesInterdits.contains(bloc.getWorld().getName())) {
            e.setCancelled(true);
            return;
        }
        long maintenant = System.currentTimeMillis();
        UUID u = p.getUniqueId();
        if (c.intervalleMs > 0) {
            Long dernier = derniersClics.put(u, maintenant);
            if (dernier != null && maintenant - dernier < c.intervalleMs) {
                e.setCancelled(true);
                return;
            }
        }
        Economie eco = plugin.economie();
        if (!eco.prete()) {
            t().envoyer(p, "commun.indisponible");
            e.setCancelled(true);
            return;
        }
        Conteneurs.Trouve trouve = conteneurs.trouver(bloc);
        if (trouve == null) {
            t().envoyer(p, "batons.pas-un-conteneur");
            e.setCancelled(true);
            return;
        }
        if (!protections.autorise(p, bloc, objet, main)) {
            // le plugin de protection a prévenu le joueur et refusera aussi le clic lui-même
            return;
        }
        if (!trouve.conteneur().peutVendre(p, bloc)) {
            e.setCancelled(true);
            return;
        }
        Tarif tarif = new Tarif(p, plugin.prix(), plugin.ventes(), x -> o.lire(x) != null);
        if (c.confirmation) {
            Confirmation conf = confirmations.get(u);
            if (conf == null || !conf.pour(bloc, maintenant)) {
                try {
                    demander(e, p, main, lu, trouve, bloc, tarif, maintenant + c.confirmationMs);
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.SEVERE, "Prix d'un coffre au bâton pour " + p.getName() + " en erreur", ex);
                    e.setCancelled(true);
                }
                return;
            }
            confirmations.remove(u);
        }
        e.setCancelled(true);
        long t0 = System.nanoTime();
        try {
            vendre(p, main, lu.baton(), trouve, bloc, tarif, o);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Vente au bâton de " + p.getName() + " en erreur", ex);
            t().envoyer(p, "batons.erreur");
        }
        mesurer(System.nanoTime() - t0);
    }

    /** Premier clic : le prix, sans rien retirer. Le clic continue (le conteneur s'ouvre) ; rien à vendre : il s'arrête. */
    private void demander(PlayerInteractEvent e, Player p, EquipmentSlot main, ObjetsBatons.Lu lu, Conteneurs.Trouve trouve, Block bloc, Tarif tarif, long jusqua) {
        Baton b = lu.baton();
        tarif.estimer(trouve.conteneur().piles(bloc, p, tarif::vendable, false));
        double total = tarif.estimationAjustee(plugin.bonus(), CANAL, b.multiplicateur());
        if (!(total > 0)) {
            t().envoyer(p, "batons.rien");
            e.setCancelled(true);
            return;
        }
        confirmations.put(p.getUniqueId(), new Confirmation(bloc.getWorld().getUID(), bloc.getX(), bloc.getY(), bloc.getZ(), jusqua));
        t().envoyer(p, "batons.confirmation", "montant", Montants.nombre(total),
                "multiplicateur", ObjetsBatons.multiplicateur(b.multiplicateur()));
        if (lien != null && main == EquipmentSlot.HAND) {
            try {
                lien.prix(p);
            } catch (RuntimeException | LinkageError ex) {
                plugin.getLogger().log(Level.WARNING, "Bâton en 3D de " + p.getName() + " en erreur", ex);
            }
        }
    }

    /** Le bâton de la main principale montre la vente ; vrai s'il montre aussi sa casse. */
    private boolean montrerVente(Player p, EquipmentSlot main, boolean derniere) {
        try {
            return lien != null && main == EquipmentSlot.HAND && lien.vente(p, derniere);
        } catch (RuntimeException | LinkageError ex) {
            // un dessin n'empêche pas le bâton de s'user
            plugin.getLogger().log(Level.WARNING, "Bâton en 3D de " + p.getName() + " en erreur", ex);
            return false;
        }
    }

    /**
     * La vente du second clic. Tout ce qui suit le retrait est protégé : une erreur avant le paiement annule ce qui a été
     * déclaré et remet les piles dans le conteneur ; le bâton ne s'use qu'après un paiement fait.
     */
    private void vendre(Player p, EquipmentSlot main, Baton b, Conteneurs.Trouve trouve, Block bloc, Tarif tarif, ObjetsBatons o) {
        List<ItemStack> retirees = trouve.conteneur().piles(bloc, p, tarif::vendable, true);
        if (retirees.isEmpty()) {
            t().envoyer(p, "batons.rien");
            return;
        }
        SHShopAPI api = plugin.api();
        double mult = b.multiplicateur();
        List<ItemStack> vendues = new ArrayList<>(retirees.size());
        List<Tarif.Lot> lots = List.of();
        double[] montants = new double[0];
        double[] verses = new double[0];
        int declares = 0;
        double aVerser = 0;
        double primeAvant = 0;
        boolean paye = false;
        // ce qui retourne au conteneur si la vente n'aboutit pas : tout, puis seulement ce qui se vend
        List<ItemStack> aRendre = retirees;
        try {
            List<ItemStack> sansPrix = new ArrayList<>();
            for (ItemStack s : retirees) {
                if (s == null || s.isEmpty()) {
                    continue;
                }
                (tarif.compter(s) > 0 ? vendues : sansPrix).add(s);
            }
            aRendre = vendues;
            if (!sansPrix.isEmpty()) {
                // un conteneur qui rend plus que ce qui se vend : remis à sa place
                rendre(p, trouve, bloc, sansPrix);
            }
            lots = tarif.vendus();
            if (lots.isEmpty()) {
                if (!vendues.isEmpty()) {
                    rendre(p, trouve, bloc, vendues);
                }
                t().envoyer(p, "batons.rien");
                return;
            }
            montants = new double[lots.size()];
            verses = new double[lots.size()];
            primeAvant = plugin.bonus().toucheTotal(p.getUniqueId(), plugin.prix().etat());
            for (int i = 0; i < lots.size(); i++) {
                Tarif.Lot l = lots.get(i);
                montants[i] = l.valeur * mult;
                verses[i] = api.declarerVente(p, l.modele, (int) Math.min(l.quantite, Integer.MAX_VALUE), montants[i], CANAL);
                declares = i + 1;
                aVerser += verses[i];
            }
            paye = payer(p, aVerser);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Vente au bâton de " + p.getName() + " en erreur avant le paiement : objets remis", ex);
        }
        if (!paye) {
            for (int i = 0; i < declares; i++) {
                Tarif.Lot l = lots.get(i);
                try {
                    api.annulerVente(p, l.modele, (int) Math.min(l.quantite, Integer.MAX_VALUE), montants[i], verses[i], CANAL);
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.WARNING, "Annulation d'une vente au bâton en erreur", ex);
                }
            }
            rendre(p, trouve, bloc, aRendre);
            plugin.getLogger().warning("Vente au bâton de " + p.getName() + " non payée (" + Montants.nombre(aVerser) + ") : objets remis");
            t().envoyer(p, "batons.erreur");
            return;
        }
        // une ligne par article, comme une vente du /shop : l'historique de l'argent sait ce qui a été vendu
        if (SHShopVenteEvent.getHandlerList().getRegisteredListeners().length > 0) {
            for (int i = 0; i < lots.size(); i++) {
                Tarif.Lot l = lots.get(i);
                try {
                    Bukkit.getPluginManager().callEvent(new SHShopVenteEvent(p, l.article.cle, l.modele.asOne(),
                            (int) Math.min(l.quantite, Integer.MAX_VALUE), verses[i], CANAL));
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.WARNING, "Détail d'une vente au bâton en erreur", ex);
                }
            }
        }
        int restantes = user(p, main, b, o);
        double prime = Math.max(0, plugin.bonus().toucheTotal(p.getUniqueId(), plugin.prix().etat()) - primeAvant);
        t().envoyer(p, "batons.vendu", "montant", Montants.nombre(aVerser), "prime", plugin.textePrime(prime),
                "multiplicateur", mult == 1.0 ? "" : t().texte("batons.multiplicateur", "valeur", ObjetsBatons.multiplicateur(mult)),
                "utilisations", String.valueOf(Math.max(0, restantes)));
        journal(p, b, trouve, bloc, lots, aVerser, restantes);
    }

    /** Remet des piles dans le conteneur ; ce qui n'y tient plus est donné au joueur. */
    private void rendre(Player p, Conteneurs.Trouve trouve, Block bloc, List<ItemStack> piles) {
        List<ItemStack> restes;
        try {
            restes = trouve.conteneur().remettre(bloc, piles);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "Piles d'une vente au bâton non remises dans le conteneur, données à " + p.getName(), ex);
            restes = piles;
        }
        if (!restes.isEmpty()) {
            Dons.donner(p, restes);
        }
    }

    /** Verse le montant ; faux si l'économie l'a refusé (rien n'est arrivé). */
    private boolean payer(Player p, double montant) {
        Economie eco = plugin.economie();
        double avant = eco.solde(p);
        try {
            return eco.verser(p, montant);
        } catch (RuntimeException ex) {
            // l'économie a levé : le solde dit si l'argent est arrivé
            boolean paye = eco.solde(p) >= avant + montant - 0.005;
            plugin.getLogger().log(Level.SEVERE, "Paiement de la vente au bâton de " + p.getName() + " en erreur ("
                    + (paye ? "versé quand même" : "non versé") + ")", ex);
            return paye;
        }
    }

    /**
     * Use le bâton tenu d'une utilisation (pas en créatif) : il est refait avec ses utilisations restantes, ou casse à 0.
     * Plusieurs bâtons empilés : un seul s'use, les autres sont rendus à part. Rend les utilisations restantes.
     */
    private int user(Player p, EquipmentSlot main, Baton b, ObjetsBatons o) {
        PlayerInventory inv = p.getInventory();
        ItemStack enMain = inv.getItem(main);
        ObjetsBatons.Lu lu = o.lire(enMain);
        if (lu == null || !lu.baton().id().equals(b.id())) {
            return b.utilisations();
        }
        if (p.getGameMode() == GameMode.CREATIVE) {
            montrerVente(p, main, false);
            return lu.utilisations();
        }
        int reste = lu.utilisations() - 1;
        boolean casseMontree = montrerVente(p, main, reste <= 0);
        ItemStack autres = enMain.getAmount() > 1 ? enMain.asQuantity(enMain.getAmount() - 1) : null;
        if (reste <= 0) {
            inv.setItem(main, null);
            if (!casseMontree) {
                p.broadcastSlotBreak(main);
            }
        } else {
            inv.setItem(main, o.creer(lu.baton(), reste, lu.maximum()));
        }
        if (autres != null) {
            Dons.donner(p, autres);
        }
        return reste;
    }

    /** Une ligne dans les fichiers du staff : qui, où, quoi en résumé, combien. Écrite hors du fil du jeu. */
    private void journal(Player p, Baton b, Conteneurs.Trouve trouve, Block bloc, List<Tarif.Lot> lots, double montant, int restantes) {
        String joueur = p.getName();
        String conteneur = nomConteneur(trouve, bloc);
        Location l = bloc.getLocation();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () ->
                ecrireJournal(joueur, conteneur, l, b, lots, montant, restantes));
    }

    private void ecrireJournal(String joueur, String conteneur, Location lieu, Baton b, List<Tarif.Lot> lots, double montant, int restantes) {
        ConfigBatons c = objets.config();
        List<Tarif.Lot> tries = new ArrayList<>(lots);
        tries.sort(Comparator.comparingDouble((Tarif.Lot l) -> l.valeur).reversed());
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(c.journalObjets, tries.size()); i++) {
            Tarif.Lot l = tries.get(i);
            parts.add(Montants.nombre(l.quantite) + " " + plugin.noms().francais(l.modele.getType()));
        }
        String objetsTexte = String.join(", ", parts);
        if (tries.size() > c.journalObjets) {
            objetsTexte += t().texte("batons.journal-autres", "nombre", String.valueOf(tries.size() - c.journalObjets));
        }
        String ligne = t().texte("batons.journal", "joueur", joueur, "conteneur", conteneur,
                "monde", lieu.getWorld().getName(), "x", String.valueOf(lieu.getBlockX()), "y", String.valueOf(lieu.getBlockY()),
                "z", String.valueOf(lieu.getBlockZ()), "baton", b.id(), "multiplicateur", ObjetsBatons.multiplicateur(b.multiplicateur()),
                "objets", objetsTexte, "montant", Montants.nombre(montant), "utilisations", String.valueOf(Math.max(0, restantes)));
        if (!ligne.isEmpty()) {
            JournalBatons.ecrire(plugin, c.journalFichier, ligne);
        }
    }

    private String nomConteneur(Conteneurs.Trouve trouve, Block bloc) {
        String nom = plugin.noms().francais(bloc.getType());
        return "jeu".equals(trouve.plugin()) ? nom : nom + " (" + trouve.plugin() + ")";
    }

    // ------------------------------------------------------------------ réunir deux bâtons

    /**
     * Un bâton posé sur un autre du même multiplicateur, dans son inventaire : ils n'en font plus qu'un, utilisations
     * additionnées, et celui qui reçoit garde son nom. Un double clic réunit d'un coup tous ceux du même nom que celui de la
     * souris (un bâton de collection, lui, ne part que si on le pose soi-même). Partout ailleurs, et entre deux
     * multiplicateurs, le clic reste celui du jeu.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void reunir(InventoryClickEvent e) {
        ItemStack souris = e.getCursor();
        ObjetsBatons o = objets;
        if (souris.isEmpty() || !o.config().reunion || !o.config().materiaux.contains(souris.getType())
                || !(e.getWhoClicked() instanceof Player p) || p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        boolean tous = e.getClick() == ClickType.DOUBLE_CLICK;
        // le sien : le staff peut avoir ouvert celui d'un autre (/invsee)
        PlayerInventory inv = p.getInventory();
        if (!tous && (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT || !inv.equals(e.getClickedInventory()))) {
            return;
        }
        ObjetsBatons.Lu lu = o.lire(souris);
        if (lu == null) {
            return;
        }
        List<ItemStack> ensemble = new ArrayList<>();
        List<Integer> cases = new ArrayList<>();
        if (tous) {
            ensemble.add(souris);
            for (int i = 0; i < inv.getStorageContents().length; i++) {
                ObjetsBatons.Lu autre = o.lire(inv.getItem(i));
                if (autre != null && ObjetsBatons.memeMultiplicateur(lu.baton(), autre.baton()) && autre.baton().nom().equals(lu.baton().nom())) {
                    ensemble.add(inv.getItem(i));
                    cases.add(i);
                }
            }
        } else {
            ensemble.add(e.getCurrentItem());
            ensemble.add(souris);
        }
        ItemStack un = ensemble.size() < 2 ? null : o.reunir(ensemble);
        if (un == null) {
            return;
        }
        e.setCancelled(true);
        if (tous) {
            for (int i : cases) {
                inv.setItem(i, null);
            }
            e.getView().setCursor(un);
        } else {
            inv.setItem(e.getSlot(), un);
            e.getView().setCursor(null);
        }
        ObjetsBatons.Lu fin = o.lire(un);
        String mult = ObjetsBatons.multiplicateur(fin.baton().multiplicateur()), reste = Montants.nombre(fin.utilisations());
        sonReunion.jouer(p);
        t().envoyer(p, "batons.reunis", "utilisations", reste, "multiplicateur", mult, "nombre", String.valueOf(ensemble.size()));
        String ligne = t().texte("batons.journal-reunion", "joueur", p.getName(), "nombre", String.valueOf(ensemble.size()), "multiplicateur", mult,
                "baton", fin.baton().id(), "utilisations", reste);
        if (!ligne.isEmpty()) {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> JournalBatons.ecrire(plugin, o.config().journalFichier, ligne));
        }
    }

    // ------------------------------------------------------------------ objets

    /** Un livre d'enchantement ou une rune d'un autre plugin glissés sur un bâton : ils seraient perdus, et le bâton peut-être avec. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void glisser(InventoryClickEvent e) {
        ItemStack souris = e.getCursor(), dessous = e.getCurrentItem();
        ObjetsBatons o = objets;
        if (!souris.isEmpty() && dessous != null && o.config().materiaux.contains(dessous.getType())
                && (souris.getType() == Material.ENCHANTED_BOOK || !souris.getPersistentDataContainer().isEmpty())
                && o.lire(dessous) != null && o.lire(souris) == null) {
            e.setCancelled(true);
        }
    }

    /** Un bâton ne s'abîme pas comme un outil (seules ses utilisations comptent). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void usure(PlayerItemDamageEvent e) {
        ObjetsBatons o = objets;
        if (o.config().materiaux.contains(e.getItem().getType()) && o.lire(e.getItem()) != null) {
            e.setCancelled(true);
        }
    }

    /** Un bâton ne sert jamais d'ingrédient (la réparation de deux outils effacerait le bâton). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void fabrication(PrepareItemCraftEvent e) {
        ObjetsBatons o = objets;
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (it != null && o.config().materiaux.contains(it.getType()) && o.lire(it) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    private boolean baton(ItemStack it) {
        return it != null && !it.isEmpty() && objets.config().materiaux.contains(it.getType()) && objets.lire(it) != null;
    }

    /** Le four fond un outil en or en une pépite. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void fonte(FurnaceSmeltEvent e) {
        if (baton(e.getSource())) {
            e.setCancelled(true);
        }
    }

    /** La meule n'en rendrait qu'un sur deux. */
    @EventHandler(priority = EventPriority.HIGH)
    public void meule(PrepareGrindstoneEvent e) {
        if (baton(e.getInventory().getUpperItem()) || baton(e.getInventory().getLowerItem())) {
            e.setResult(null);
        }
    }

    /** À l'enclume, un bâton se renomme ; un livre ou un second bâton y seraient perdus. */
    @EventHandler(priority = EventPriority.HIGH)
    public void enclume(PrepareAnvilEvent e) {
        ItemStack ajoute = e.getInventory().getSecondItem();
        if (baton(ajoute) || ajoute != null && !ajoute.isEmpty() && baton(e.getInventory().getFirstItem())) {
            e.setResult(null);
        }
    }

    /** Un fabricateur répare comme une grille. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void fabricateur(CrafterCraftEvent e) {
        ObjetsBatons o = objets;
        if (!o.config().materiaux.contains(e.getResult().getType()) || !(e.getBlock().getState(false) instanceof Crafter c)) {
            return;
        }
        for (ItemStack it : c.getInventory().getContents()) {
            if (it != null && o.lire(it) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void depart(PlayerQuitEvent e) {
        confirmations.remove(e.getPlayer().getUniqueId());
        derniersClics.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ commandes et mesures

    /** Donne des bâtons à un joueur en ligne (sur son fil), comme un /give : ce qui ne tient pas est posé sur lui. */
    public void donner(Player cible, Baton b, int quantite, int utilisations) {
        plugin.surFilDuJoueur(cible, () -> {
            ItemStack[] dons = new ItemStack[quantite];
            for (int i = 0; i < quantite; i++) {
                dons[i] = objets.creer(b, utilisations);
            }
            Dons.donner(cible, dons);
        });
    }

    private synchronized void mesurer(long nanos) {
        couts[(int) (nombreCouts++ % couts.length)] = nanos;
    }

    /** {médiane du coût d'une vente au bâton en ns, nombre depuis le démarrage}, null sans mesure. */
    public synchronized long[] mediane() {
        int n = (int) Math.min(nombreCouts, couts.length);
        if (n == 0) {
            return null;
        }
        long[] c = java.util.Arrays.copyOf(couts, n);
        java.util.Arrays.sort(c);
        return new long[]{c[n / 2], nombreCouts};
    }
}
