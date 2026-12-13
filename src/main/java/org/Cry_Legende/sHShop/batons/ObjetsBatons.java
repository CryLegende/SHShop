package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.Textes;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Les objets bâtons : fabrication et lecture. Un bâton porte trois données de la boutique : son id (shshop:baton), ses
 * utilisations restantes (shshop:utilisations) et l'empreinte de son apparence (shshop:apparence). Un bâton d'un format
 * plus ancien encore en circulation porte son id et ses utilisations à la racine de ses données (tool-type et
 * tool-uses) : il est reconnu pareil, avec les mêmes utilisations, et marqué « ancien » pour être refait.
 */
public final class ObjetsBatons {

    /** Données à la racine des bâtons d'avant (id en minuscules, utilisations restantes). */
    static final String ANCIEN_ID = "tool-type";
    static final String ANCIENNES_UTILISATIONS = "tool-uses";

    /** Un bâton lu dans un objet. {@code ancien} : l'objet n'est pas exactement le bâton actuel et doit être refait. */
    public record Lu(Baton baton, int utilisations, boolean ancien) {
    }

    private final NamespacedKey cleBaton;
    private final NamespacedKey cleUtilisations;
    private final NamespacedKey cleApparence;
    private final ConfigBatons config;

    public ObjetsBatons(Plugin plugin, ConfigBatons config) {
        this.cleBaton = new NamespacedKey(plugin, "baton");
        this.cleUtilisations = new NamespacedKey(plugin, "utilisations");
        this.cleApparence = new NamespacedKey(plugin, "apparence");
        this.config = config;
    }

    public ConfigBatons config() {
        return config;
    }

    /** Le multiplicateur tel qu'il s'affiche (« 1,30 », « 1 »). */
    public static String multiplicateur(double m) {
        return Montants.nombre(m);
    }

    /** Un bâton neuf (quantité 1) avec ces utilisations restantes. */
    public ItemStack creer(Baton b, int utilisations) {
        ItemStack it = ItemStack.of(b.materiau());
        String mult = multiplicateur(b.multiplicateur());
        it.editMeta(meta -> {
            meta.displayName(Textes.objet(b.remplir(b.nom(), utilisations, mult)));
            List<String> lignes = new ArrayList<>(b.description().size());
            for (String l : b.description()) {
                lignes.add(b.remplir(l, utilisations, mult));
            }
            meta.lore(lignes.isEmpty() ? null : Textes.objets(lignes));
            if (b.brillant()) {
                meta.setEnchantmentGlintOverride(true);
            }
            if (!b.modele().isEmpty()) {
                meta.setItemModel(NamespacedKey.fromString(b.modele().toLowerCase(Locale.ROOT)));
            }
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(cleBaton, PersistentDataType.STRING, b.id());
            pdc.set(cleUtilisations, PersistentDataType.INTEGER, utilisations);
            pdc.set(cleApparence, PersistentDataType.INTEGER, b.apparence());
        });
        return it;
    }

    /**
     * Le bâton porté par cet objet, ou null (pas un bâton, ou bâton d'un id qui n'est plus dans batons.yml). Le matériau
     * est regardé d'abord : un objet qui ne peut pas être un bâton ne coûte presque rien.
     */
    public Lu lire(ItemStack objet) {
        if (objet == null || objet.isEmpty() || !config.materiaux.contains(objet.getType()) || !objet.hasItemMeta()) {
            return null;
        }
        var pdc = objet.getPersistentDataContainer();
        String id = pdc.get(cleBaton, PersistentDataType.STRING);
        if (id != null) {
            Baton b = config.baton(id);
            if (b == null) {
                return null;
            }
            Integer u = pdc.get(cleUtilisations, PersistentDataType.INTEGER);
            Integer ap = pdc.get(cleApparence, PersistentDataType.INTEGER);
            boolean refaire = u == null || ap == null || ap != b.apparence() || objet.getType() != b.materiau();
            return new Lu(b, u == null ? b.utilisations() : u, refaire);
        }
        return lireAncien(objet);
    }

    /** Un bâton d'avant : id et utilisations à la racine des données de l'objet. */
    private Lu lireAncien(ItemStack objet) {
        ItemMeta meta = objet.getItemMeta();
        String composants = meta == null ? null : meta.getAsComponentString();
        String id = Snbt.cleDesDonnees(composants, ANCIEN_ID);
        Baton b = config.baton(id);
        if (b == null) {
            return null;
        }
        int u = b.utilisations();
        String brut = Snbt.cleDesDonnees(composants, ANCIENNES_UTILISATIONS);
        if (brut != null) {
            try {
                u = Integer.parseInt(brut.strip());
            } catch (NumberFormatException ignored) {
                // nombre illisible : les utilisations d'un bâton neuf
            }
        }
        return new Lu(b, u, true);
    }

    /** Le bâton actuel pour un objet lu « ancien », à la quantité de l'objet ; null si l'objet n'est pas un bâton à refaire. */
    public ItemStack refaire(ItemStack objet) {
        Lu lu = lire(objet);
        if (lu == null || !lu.ancien()) {
            return null;
        }
        ItemStack neuf = creer(lu.baton(), lu.utilisations());
        neuf.setAmount(objet.getAmount());
        return neuf;
    }
}
