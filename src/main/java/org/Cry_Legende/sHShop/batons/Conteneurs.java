package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHShop.api.ConteneurVente;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Les conteneurs qu'un bâton sait vendre : ceux que d'autres plugins enregistrent ({@link ConteneurVente}, par le
 * ServicesManager), puis les conteneurs ordinaires du jeu listés dans batons.yml (coffres, tonneaux…). La liste des
 * enregistrés est relue quand un service arrive ou part, jamais à chaque clic.
 */
final class Conteneurs implements Listener {

    /** Un conteneur trouvé pour un bloc, avec le nom du plugin qui le gère (journal). */
    record Trouve(ConteneurVente conteneur, String plugin) {
    }

    private record Enregistre(ConteneurVente conteneur, String plugin) {
    }

    private final Logger log;
    private final Supplier<Set<Material>> ordinaires;
    private final Ordinaire ordinaire;
    private volatile List<Enregistre> enregistres;

    /** {@code ouvert} : prévient un joueur que le conteneur est ouvert par un autre (rien n'est vendu). */
    Conteneurs(Supplier<Set<Material>> ordinaires, java.util.function.Consumer<Player> ouvert, Logger log) {
        this.log = log;
        this.ordinaires = ordinaires;
        this.ordinaire = new Ordinaire(ouvert);
    }

    /** Le conteneur de ce bloc, ou null si un bâton ne peut pas le vendre. */
    Trouve trouver(Block bloc) {
        for (Enregistre e : liste()) {
            try {
                if (e.conteneur.gere(bloc)) {
                    return new Trouve(e.conteneur, e.plugin);
                }
            } catch (RuntimeException | LinkageError ex) {
                log.warning("Conteneur de " + e.plugin + " en erreur : " + ex);
            }
        }
        return ordinaires.get().contains(bloc.getType()) ? new Trouve(ordinaire, "jeu") : null;
    }

    private List<Enregistre> liste() {
        List<Enregistre> l = enregistres;
        if (l == null) {
            List<Enregistre> lus = new ArrayList<>();
            Collection<RegisteredServiceProvider<ConteneurVente>> rs = Bukkit.getServicesManager().getRegistrations(ConteneurVente.class);
            // déjà triés par priorité, la plus haute d'abord
            for (RegisteredServiceProvider<ConteneurVente> r : rs) {
                lus.add(new Enregistre(r.getProvider(), r.getPlugin().getName()));
            }
            l = List.copyOf(lus);
            enregistres = l;
        }
        return l;
    }

    @EventHandler
    public void arrivee(ServiceRegisterEvent e) {
        if (e.getProvider().getService() == ConteneurVente.class) {
            enregistres = null;
        }
    }

    @EventHandler
    public void depart(ServiceUnregisterEvent e) {
        if (e.getProvider().getService() == ConteneurVente.class) {
            enregistres = null;
        }
    }

    /** Noms des plugins qui ont enregistré un conteneur (console, /shshop baton list). */
    List<String> plugins() {
        List<String> out = new ArrayList<>();
        for (Enregistre e : liste()) {
            out.add(e.plugin);
        }
        return out;
    }

    /**
     * Un joueur a ce conteneur ouvert. Un grand coffre est assemblé à neuf à chaque lecture et ne connaît pas ses
     * spectateurs : ce sont ses deux moitiés qui savent qui les regarde.
     */
    static boolean regarde(Inventory inv) {
        return inv instanceof DoubleChestInventory grand
                ? !grand.getLeftSide().getViewers().isEmpty() || !grand.getRightSide().getViewers().isEmpty()
                : !inv.getViewers().isEmpty();
    }

    /**
     * Les piles que {@code vendable} accepte, retirées ensuite si {@code retirer}. Une pile retirée est rendue telle quelle :
     * la vente la reconnaît.
     */
    static List<ItemStack> choisir(Inventory inv, Predicate<ItemStack> vendable, boolean retirer) {
        List<ItemStack> piles = new ArrayList<>();
        List<Integer> cases = new ArrayList<>();
        ItemStack[] contenu = inv.getContents();
        for (int i = 0; i < contenu.length; i++) {
            ItemStack it = contenu[i];
            if (it != null && !it.isEmpty() && vendable.test(it)) {
                piles.add(it);
                cases.add(i);
            }
        }
        if (retirer) {
            for (int c : cases) {
                inv.setItem(c, null);
            }
        }
        return piles;
    }

    /**
     * Coffre, coffre piégé, tonneau, boîte de Shulker posés : l'inventaire du bloc (un grand coffre en entier). Toutes les
     * piles sont choisies avant que la première case se vide, sur le fil du bloc : une erreur pendant le tri ne perd rien.
     * Un conteneur qu'un autre joueur regarde ne se vend pas : il ne se vide pas sous ses yeux.
     */
    private static final class Ordinaire implements ConteneurVente {

        private final java.util.function.Consumer<Player> ouvert;

        Ordinaire(java.util.function.Consumer<Player> ouvert) {
            this.ouvert = ouvert;
        }

        @Override
        public boolean gere(Block bloc) {
            return true;
        }

        @Override
        public boolean peutVendre(Player joueur, Block bloc) {
            Inventory inv = inventaire(bloc);
            if (inv != null && regarde(inv)) {
                ouvert.accept(joueur);
                return false;
            }
            return true;
        }

        private static Inventory inventaire(Block bloc) {
            BlockState s = bloc.getState(false);
            return s instanceof Container c ? c.getInventory() : null;
        }

        @Override
        public List<ItemStack> piles(Block bloc, Player joueur, Predicate<ItemStack> vendable, boolean retirer) {
            Inventory inv = inventaire(bloc);
            if (inv == null) {
                return List.of();
            }
            return choisir(inv, vendable, retirer);
        }

        @Override
        public List<ItemStack> remettre(Block bloc, List<ItemStack> piles) {
            Inventory inv = inventaire(bloc);
            if (inv == null) {
                return piles;
            }
            List<ItemStack> restes = new ArrayList<>();
            for (ItemStack p : piles) {
                restes.addAll(inv.addItem(p.clone()).values());
            }
            return restes;
        }
    }
}
