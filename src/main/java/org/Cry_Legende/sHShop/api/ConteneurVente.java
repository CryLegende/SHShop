package org.Cry_Legende.sHShop.api;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Predicate;

/**
 * Un conteneur qu'un bâton de vente de la boutique sait vendre, fourni par un autre plugin (coffres à pages, réserves de
 * shops…). Il s'enregistre par le ServicesManager de Bukkit :
 * <pre>getServer().getServicesManager().register(ConteneurVente.class, conteneur, plugin, ServicePriority.Normal);</pre>
 * Bukkit le retire tout seul à l'arrêt du plugin. Les coffres, coffres piégés, tonneaux et boîtes de Shulker ordinaires
 * sont gérés par la boutique elle-même ; un conteneur enregistré passe avant eux.
 * <p>
 * Toutes les méthodes sont appelées sur le fil du bloc cliqué (celui du joueur), pendant son clic.
 */
public interface ConteneurVente {

    /** Ce bloc est un de vos conteneurs. Appelé à chaque clic avec un bâton : doit être immédiat (une table, pas de lecture). */
    boolean gere(Block bloc);

    /**
     * Ce joueur peut vendre le contenu de ce conteneur (ses droits d'ouverture). Un refus prévient le joueur s'il le faut :
     * la boutique ne dit rien de plus. Les protections du monde (îles, régions) ont déjà été vérifiées.
     */
    boolean peutVendre(Player joueur, Block bloc);

    /**
     * Les piles que « vendable » accepte. Sans {@code retirer} : simple lecture, pour le prix montré avant la vente (les
     * piles rendues ne doivent pas être gardées ni changées). Avec {@code retirer} : chaque pile acceptée est retirée du
     * conteneur pendant la même lecture, sous son verrou, et rendue ; la boutique paie exactement ce qui est rendu. Une
     * pile qui n'a pas pu être retirée n'est pas rendue.
     */
    List<ItemStack> piles(Block bloc, Player joueur, Predicate<ItemStack> vendable, boolean retirer);

    /**
     * Remet dans le conteneur des piles retirées par {@link #piles} (paiement refusé par l'économie). Rend ce qui n'a pas
     * pu être remis : la boutique le donne au joueur.
     */
    List<ItemStack> remettre(Block bloc, List<ItemStack> piles);
}
