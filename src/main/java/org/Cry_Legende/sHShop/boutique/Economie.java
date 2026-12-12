package org.Cry_Legende.sHShop.boutique;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * L'argent, par Vault. Le fournisseur est cherché au premier besoin (la boutique démarre avant EssentialsX) et oublié
 * dès qu'un fournisseur arrive ou part.
 */
public final class Economie implements Listener {

    private volatile Economy eco;

    /** Le fournisseur d'argent, ou null s'il n'y en a pas encore. */
    public Economy get() {
        Economy e = eco;
        if (e == null) {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            e = rsp == null ? null : rsp.getProvider();
            eco = e;
        }
        return e;
    }

    public boolean prete() {
        return get() != null;
    }

    public double solde(OfflinePlayer p) {
        Economy e = get();
        return e == null ? 0 : e.getBalance(p);
    }

    public boolean a(OfflinePlayer p, double montant) {
        Economy e = get();
        return e != null && e.has(p, montant);
    }

    /** Verse le montant ; faux si l'économie l'a refusé. */
    public boolean verser(OfflinePlayer p, double montant) {
        if (montant <= 0) {
            return true;
        }
        Economy e = get();
        if (e == null) {
            return false;
        }
        EconomyResponse r = e.depositPlayer(p, montant);
        return r != null && r.transactionSuccess();
    }

    /** Prélève le montant ; faux si l'économie l'a refusé (rien n'est prélevé). */
    public boolean prelever(OfflinePlayer p, double montant) {
        if (montant <= 0) {
            return true;
        }
        Economy e = get();
        if (e == null) {
            return false;
        }
        EconomyResponse r = e.withdrawPlayer(p, montant);
        return r != null && r.transactionSuccess();
    }

    @EventHandler
    public void arrivee(ServiceRegisterEvent e) {
        if (e.getProvider().getService() == Economy.class) {
            eco = null;
        }
    }

    @EventHandler
    public void depart(ServiceUnregisterEvent e) {
        if (e.getProvider().getService() == Economy.class) {
            eco = null;
        }
    }
}
