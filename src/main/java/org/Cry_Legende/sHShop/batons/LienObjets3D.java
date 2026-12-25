package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sH3DItems.api.Objets3D;
import org.Cry_Legende.sHShop.SHShop;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * Les bâtons de vente montrés en 3D dans la main, par SH3DItems. La boutique dit quel modèle et quel aspect, et quand le bâton fait un geste ; vendre
 * se passe exactement pareil sans lui. Seule classe qui touche à SH3DItems : elle n'est chargée que s'il est là.
 */
final class LienObjets3D implements Listener {

    private final SHShop plugin;
    private final Batons batons;

    private LienObjets3D(SHShop plugin, Batons batons) {
        this.plugin = plugin;
        this.batons = batons;
    }

    /** Null sans SH3DItems, ou avec une version qui ne sait pas répondre. */
    static LienObjets3D brancher(SHShop plugin, Batons batons) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("SH3DItems")) {
            return null;
        }
        try {
            LienObjets3D l = new LienObjets3D(plugin, batons);
            l.regler();
            plugin.getServer().getPluginManager().registerEvents(l, plugin);
            return l;
        } catch (LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "Bâtons de vente : cette version de SH3DItems n'est pas la bonne, ils gardent leur image ordinaire.", e);
            return null;
        }
    }

    private static Objets3D api() {
        return Bukkit.getServicesManager().load(Objets3D.class);
    }

    /** Les bâtons et leurs aspects ont pu changer : tout est relu. */
    void regler() {
        Objets3D api = api();
        if (api != null) {
            api.brancher(plugin, batons.objets().config().materiaux, objet -> {
                ObjetsBatons o = batons.objets();
                Affichage3D a = o.config().affichage;
                // un bâton d'un format d'avant devient le bâton actuel dès qu'il sert : d'ici là, il garde son image
                ObjetsBatons.Lu lu = a.modele().isEmpty() ? null : o.lireActuel(objet);
                return lu == null ? null : vue(a, lu);
            });
        }
    }

    private static Objets3D.Vue vue(Affichage3D a, ObjetsBatons.Lu lu) {
        List<String> traits = new ArrayList<>(2);
        String aspect = a.aspect(lu.baton().id(), lu.baton().multiplicateur());
        if (aspect != null) {
            traits.add(aspect);
        }
        if (a.ruban() > 0 && lu.maximum() >= a.ruban()) {
            traits.add("dore");
        }
        return new Objets3D.Vue(a.modele(), traits, lu.utilisations() / (double) Math.max(1, lu.maximum()), "x" + Affichage3D.court(lu.baton().multiplicateur()));
    }

    /** SH3DItems a redémarré : il ne sait plus rien. */
    @EventHandler
    public void surService(ServiceRegisterEvent e) {
        if (e.getProvider().getService() == Objets3D.class) {
            regler();
        }
    }

    /** Le prix d'un coffre vient d'être montré. */
    void prix(Player p) {
        Objets3D api = api();
        if (api != null) {
            api.geste(p, "prix");
        }
    }

    /** Un coffre vient d'être vendu, le bâton va s'user. {@code derniere} : il casse. Rend vrai si sa casse se voit déjà. */
    boolean vente(Player p, boolean derniere) {
        Objets3D api = api();
        if (api == null) {
            return false;
        }
        if (derniere) {
            return api.briser(p, "vente");
        }
        api.geste(p, "vente");
        return false;
    }
}
