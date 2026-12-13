package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.api.SHShopAPI;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Journal;
import org.Cry_Legende.sHShop.donnees.TotauxJour;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** L'API publique : prix d'un objet et ventes déclarées par d'autres plugins. Rien n'y bloque ni n'attend la base. */
final class ApiShop implements SHShopAPI {

    // coût d'un prix (une demande sur 64 est mesurée)
    final LongAdder prixNombre = new LongAdder();
    final LongAdder prixNanos = new LongAdder();
    private final AtomicLong demandes = new AtomicLong();
    private final SHShop plugin;
    private volatile boolean arrete;
    private volatile long derniereAlerte;

    ApiShop(SHShop plugin) {
        this.plugin = plugin;
    }

    @Override
    public double prixVente(OfflinePlayer joueur, ItemStack objet) {
        boolean mesure = (demandes.incrementAndGet() & 63) == 0;
        long t0 = mesure ? System.nanoTime() : 0;
        double v = prix(joueur, objet, true);
        if (mesure) {
            prixNanos.add(System.nanoTime() - t0);
            prixNombre.increment();
        }
        return v;
    }

    @Override
    public double prixAchat(OfflinePlayer joueur, ItemStack objet) {
        return prix(joueur, objet, false);
    }

    private double prix(OfflinePlayer joueur, ItemStack objet, boolean vente) {
        if (objet == null || objet.isEmpty()) {
            return -1;
        }
        Player p = joueur == null ? null : joueur.getPlayer();
        MoteurPrix m = plugin.prix();
        EtatPrix e = m.etat();
        Article a = vente ? e.catalogue.pourVente(objet, p) : e.catalogue.pourAchat(objet, p);
        if (a == null) {
            return -1;
        }
        double[] mods = m.modificateurs(p);
        return vente ? m.vente(e, a, mods) : m.achat(e, a, mods);
    }

    /** L'arrêt du plugin : une instance gardée par un autre plugin ne compte plus rien (et le dit). */
    void arreter() {
        arrete = true;
    }

    private boolean arreteSignale(String quoi) {
        if (!arrete) {
            return false;
        }
        long maintenant = System.currentTimeMillis();
        if (maintenant - derniereAlerte > 60_000) {
            derniereAlerte = maintenant;
            plugin.getLogger().warning("SHShop est arrêté : " + quoi + " non comptée (relire SHShopAPI.get() après un rechargement).");
        }
        return true;
    }

    private static String canal(String canal) {
        String c = canal == null || canal.isBlank() ? "autre" : canal.strip().toLowerCase(Locale.ROOT);
        return c.length() > 16 ? c.substring(0, 16) : c;
    }

    private String cle(ItemStack objet) {
        Article a = plugin.prix().etat().catalogue.pourVente(objet, null);
        return a != null ? a.cle : "?:" + objet.getType().name().toLowerCase(Locale.ROOT);
    }

    @Override
    public double declarerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, String canal) {
        if (joueur == null || objet == null || quantite <= 0 || !(montantBrut > 0) || !Double.isFinite(montantBrut)) {
            return montantBrut > 0 && Double.isFinite(montantBrut) ? montantBrut : 0;
        }
        if (arreteSignale("une vente déclarée")) {
            return montantBrut;
        }
        double brut = MoteurPrix.arrondir(montantBrut);
        UUID uuid = joueur.getUniqueId();
        Reglages r = plugin.reglages();
        Bareme b = r.bareme;
        TotauxJour.Application app = plugin.totaux().appliquer(uuid, brut, b);
        String cle = cle(objet);
        String c = canal(canal);
        String nom = joueur.getName() == null ? "?" : joueur.getName();
        plugin.journal().noter(new Journal.Mouvement(System.currentTimeMillis(), plugin.totaux().aujourdhui(), uuid, nom,
                Journal.Type.VENTE, c, cle, objet.getType().name(), quantite, app.net(), brut, false));
        if (r.classementCanaux.contains(c)) {
            plugin.classement().ajouter(cle, objet.getType(), quantite, app.net());
        }
        // le barème n'est jamais silencieux : le joueur est prévenu quand une vente lui fait franchir un seuil
        Bareme.Tranche avant = b.tranche(app.avant());
        Bareme.Tranche apres = b.tranche(app.avant() + brut);
        Player p = joueur.getPlayer();
        if (apres != null && apres != avant && p != null) {
            plugin.annoncerBareme(p, apres);
        }
        // barème coupé (ou sans retenue) : exactement le montant donné, sans arrondi
        return b.actif() && app.net() < brut - 0.004 ? app.net() : montantBrut;
    }

    @Override
    public boolean estUnBaton(ItemStack objet) {
        return plugin.batons() != null && plugin.batons().objets().lire(objet) != null;
    }

    @Override
    public void annulerVente(OfflinePlayer joueur, ItemStack objet, int quantite, double montantBrut, double montantVerse, String canal) {
        if (joueur == null || objet == null || quantite <= 0 || !Double.isFinite(montantBrut) || !Double.isFinite(montantVerse)
                || arreteSignale("une annulation de vente")) {
            return;
        }
        double brut = MoteurPrix.arrondir(Math.max(0, montantBrut));
        double verse = MoteurPrix.arrondir(Math.max(0, montantVerse));
        UUID uuid = joueur.getUniqueId();
        plugin.totaux().annuler(uuid, brut, verse);
        String cle = cle(objet);
        String c = canal(canal);
        String nom = joueur.getName() == null ? "?" : joueur.getName();
        plugin.journal().noter(new Journal.Mouvement(System.currentTimeMillis(), plugin.totaux().aujourdhui(), uuid, nom,
                Journal.Type.VENTE, c, cle, objet.getType().name(), -quantite, -verse, -brut, false));
        if (plugin.reglages().classementCanaux.contains(c)) {
            plugin.classement().retirer(cle, quantite, verse);
        }
    }
}
