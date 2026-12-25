package org.Cry_Legende.sHShop.catalogue;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.socle.NomsJeu;
import org.Cry_Legende.sHShop.Cles;
import org.Cry_Legende.sHShop.Textes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.logging.Logger;

/**
 * Un objet décrit dans une config. Forme courte : le matériau seul (« STONE »). Forme longue : une section avec
 * materiau, quantite, nom, lore, enchantements, brillant, modele, donnees-modele, texture (tête en base64) et
 * cacher-infobulles. Rien n'est créé à la lecture : l'objet est construit au moment de l'afficher ou de le donner.
 */
public final class DescriptionObjet {

    private static final List<String> CLES = List.of("materiau", "quantite", "nom", "lore", "enchantements", "brillant", "modele",
            "donnees-modele", "texture", "cacher-infobulles", "voile", "sans-voile");

    /** Matériau, ou null : celui de l'article (bouton des piles). */
    public final Material materiau;
    public final int quantite;
    public final String nom;
    public final List<String> lore;
    public final Map<String, Integer> enchantements;
    public final Boolean brillant;
    public final String modele;
    public final Float donneesModele;
    public final String texture;
    public final boolean cacherInfobulles;
    /** Dans un menu : l'objet se voile de blanc, il n'y a rien à y faire. {@code sansVoile} : l'objet de qui ne verrait pas le voile, ou null. */
    public final boolean voile;
    public final Material sansVoile;

    public DescriptionObjet(Material materiau, int quantite, String nom, List<String> lore, Map<String, Integer> enchantements,
                            Boolean brillant, String modele, Float donneesModele, String texture, boolean cacherInfobulles) {
        this(materiau, quantite, nom, lore, enchantements, brillant, modele, donneesModele, texture, cacherInfobulles, false, null);
    }

    private DescriptionObjet(Material materiau, int quantite, String nom, List<String> lore, Map<String, Integer> enchantements,
                             Boolean brillant, String modele, Float donneesModele, String texture, boolean cacherInfobulles,
                             boolean voile, Material sansVoile) {
        this.materiau = materiau;
        this.quantite = Math.clamp(quantite, 1, 99);
        this.nom = nom;
        this.lore = List.copyOf(lore);
        this.enchantements = Map.copyOf(enchantements);
        this.brillant = brillant;
        this.modele = modele == null || modele.isBlank() ? null : modele.strip();
        this.donneesModele = donneesModele;
        this.texture = texture == null || texture.isBlank() ? null : texture.strip();
        this.cacherInfobulles = cacherInfobulles;
        this.voile = voile;
        this.sansVoile = sansVoile;
    }

    public static DescriptionObjet simple(Material materiau) {
        return new DescriptionObjet(materiau, 1, null, List.of(), Map.of(), null, null, null, null, false);
    }

    /** L'objet ne porte aucune donnée en plus de son matériau (nom, description, enchantements, modèle, tête...). */
    public boolean sansDonnees() {
        return nom == null && lore.isEmpty() && enchantements.isEmpty() && brillant == null && modele == null
                && donneesModele == null && texture == null && !cacherInfobulles;
    }

    /**
     * Lit la description sous « cle » : texte (matériau), section (forme longue), ou rien. Un texte vide rend null sans
     * avertissement. {@code materiauVide} : un matériau vide ou absent dans la forme longue est permis (null).
     */
    public static DescriptionObjet lire(ConfigurationSection parent, String cle, String ou, Predicate<Material> valide,
                                        boolean materiauVide, Consumer<String> avertir) {
        if (parent == null || !parent.contains(cle)) {
            return null;
        }
        if (parent.isConfigurationSection(cle)) {
            return lireSection(parent.getConfigurationSection(cle), ou, valide, materiauVide, avertir);
        }
        String texte = parent.getString(cle, "");
        if (texte.isBlank()) {
            return null;
        }
        Material m = materiau(texte, ou, valide, avertir);
        return m == null ? null : simple(m);
    }

    private static DescriptionObjet lireSection(ConfigurationSection lue, String ou, Predicate<Material> valide, boolean materiauVide,
                                                Consumer<String> avertir) {
        // l'objet tel qu'il est écrit : une description retirée par le staff ne revient pas du jar ; absent du fichier du
        // serveur, celui du jar en entier
        ConfigurationSection s = new MemoryConfiguration();
        (lue.getKeys(false).isEmpty() && lue.getDefaultSection() != null ? lue.getDefaultSection() : lue).getValues(false).forEach(s::set);
        Cles.verifier(s, CLES, ou, avertir);
        String nomMat = s.getString("materiau", "");
        Material m = null;
        if (!nomMat.isBlank()) {
            m = materiau(nomMat, ou, valide, avertir);
            if (m == null) {
                return null;
            }
        } else if (!materiauVide) {
            avertir.accept(ou + " : materiau absent");
            return null;
        }
        Map<String, Integer> enchantements = new LinkedHashMap<>();
        ConfigurationSection e = s.getConfigurationSection("enchantements");
        if (e != null) {
            for (String nom : e.getKeys(false)) {
                enchantements.put(nom, Math.max(1, e.getInt(nom, 1)));
            }
        }
        Float donnees = s.contains("donnees-modele") ? (float) s.getDouble("donnees-modele") : null;
        Boolean brillant = s.contains("brillant") ? s.getBoolean("brillant") : null;
        List<String> lore = s.isList("lore") ? s.getStringList("lore") : List.of();
        String nom = s.contains("nom") && s.getString("nom") != null ? s.getString("nom") : null;
        String autre = s.getString("sans-voile", "");
        return new DescriptionObjet(m, s.getInt("quantite", 1), nom, lore, enchantements, brillant, s.getString("modele"),
                donnees, s.getString("texture"), s.getBoolean("cacher-infobulles", false), s.getBoolean("voile", false),
                autre.isBlank() ? null : materiau(autre, ou + " sans-voile", valide, avertir));
    }

    private static Material materiau(String nom, String ou, Predicate<Material> valide, Consumer<String> avertir) {
        Material m = Material.matchMaterial(nom.strip());
        if (m == null || !valide.test(m)) {
            avertir.accept(ou + " : objet inconnu « " + nom + " »");
            return null;
        }
        return m;
    }

    /**
     * Construit l'objet. {@code texte} prépare chaque texte (placeholders du joueur) ; {@code defaut} remplace un matériau
     * absent ; {@code loreEnPlus} s'ajoute sous la description ; quantite > 0 remplace la quantité décrite.
     */
    public ItemStack construire(UnaryOperator<String> texte, Material defaut, List<Component> loreEnPlus, int quantiteVoulue, Logger log) {
        Material m = materiau != null ? materiau : defaut;
        if (m == null) {
            m = Material.STONE;
        }
        ItemStack objet = new ItemStack(m, Math.clamp(quantiteVoulue > 0 ? quantiteVoulue : quantite, 1, 99));
        if (sansDonnees() && (loreEnPlus == null || loreEnPlus.isEmpty())) {
            return objet;
        }
        ItemMeta meta = objet.getItemMeta();
        if (meta == null) {
            return objet;
        }
        if (nom != null) {
            meta.customName(Textes.objet(texte.apply(nom)));
        }
        List<Component> lignes = new ArrayList<>();
        for (String l : lore) {
            lignes.add(Textes.objet(texte.apply(l)));
        }
        if (loreEnPlus != null) {
            lignes.addAll(loreEnPlus);
        }
        if (!lignes.isEmpty()) {
            meta.lore(lignes);
        }
        for (Map.Entry<String, Integer> e : enchantements.entrySet()) {
            Enchantment ench = NomsJeu.enchantement(e.getKey(), log, "enchantement");
            if (ench != null) {
                meta.addEnchant(ench, e.getValue(), true);
            }
        }
        if (brillant != null) {
            meta.setEnchantmentGlintOverride(brillant);
        }
        if (modele != null) {
            NamespacedKey cle = NamespacedKey.fromString(modele.toLowerCase(Locale.ROOT));
            if (cle != null) {
                meta.setItemModel(cle);
            }
        }
        if (donneesModele != null) {
            CustomModelDataComponent c = meta.getCustomModelDataComponent();
            c.setFloats(List.of(donneesModele));
            meta.setCustomModelDataComponent(c);
        }
        if (texture != null && meta instanceof SkullMeta tete) {
            PlayerProfile profil = Bukkit.createProfile(UUID.nameUUIDFromBytes(texture.getBytes(java.nio.charset.StandardCharsets.UTF_8)), null);
            profil.setProperty(new ProfileProperty("textures", texture));
            tete.setPlayerProfile(profil);
        }
        if (cacherInfobulles) {
            meta.setHideTooltip(true);
        }
        objet.setItemMeta(meta);
        return objet;
    }
}
