package org.Cry_Legende.sHShop.batons;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredListener;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Les protections du monde (îles, régions) avant une vente : le clic du joueur est rejoué, en clic droit sur le bloc, aux
 * seuls écouteurs des plugins listés dans batons.yml (protections), jusqu'à la priorité NORMAL. Un refus de l'un d'eux
 * (bloc refusé) refuse la vente ; il prévient lui-même le joueur, comme quand il ouvre le coffre. La vente se décide plus
 * tôt que ces plugins dans le clic réel : c'est ce qui laisse le premier clic ouvrir le coffre derrière la confirmation.
 */
final class Protections implements Listener {

    private final Supplier<List<String>> plugins;
    private final Logger log;
    private volatile List<RegisteredListener> ecouteurs;

    Protections(Supplier<List<String>> plugins, Logger log) {
        this.plugins = plugins;
        this.log = log;
    }

    /** Vrai si aucun plugin de protection ne refuse ce clic. */
    boolean autorise(Player joueur, Block bloc, ItemStack objet, EquipmentSlot main) {
        List<RegisteredListener> l = liste();
        if (l.isEmpty()) {
            return true;
        }
        PlayerInteractEvent essai = new PlayerInteractEvent(joueur, Action.RIGHT_CLICK_BLOCK, objet, bloc, BlockFace.SELF, main);
        for (RegisteredListener r : l) {
            try {
                r.callEvent(essai);
            } catch (EventException | RuntimeException e) {
                log.warning("Protection de " + r.getPlugin().getName() + " en erreur pendant une vente au bâton : " + e);
            }
        }
        return essai.useInteractedBlock() != Event.Result.DENY;
    }

    /** À relire : un plugin est arrivé ou parti, ou batons.yml a changé. */
    void oublier() {
        ecouteurs = null;
    }

    private List<RegisteredListener> liste() {
        List<RegisteredListener> l = ecouteurs;
        if (l == null) {
            Set<String> noms = Set.copyOf(plugins.get());
            List<RegisteredListener> lus = new ArrayList<>();
            for (RegisteredListener r : PlayerInteractEvent.getHandlerList().getRegisteredListeners()) {
                if (r.getPriority().ordinal() <= EventPriority.NORMAL.ordinal() && noms.contains(r.getPlugin().getName())) {
                    lus.add(r);
                }
            }
            lus.sort(Comparator.comparing(RegisteredListener::getPriority));
            l = List.copyOf(lus);
            ecouteurs = l;
        }
        return l;
    }

    @EventHandler
    public void pluginDemarre(PluginEnableEvent e) {
        ecouteurs = null;
    }

    @EventHandler
    public void pluginArrete(PluginDisableEvent e) {
        ecouteurs = null;
    }
}
