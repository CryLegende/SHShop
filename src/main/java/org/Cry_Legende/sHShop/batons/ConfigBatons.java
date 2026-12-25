package org.Cry_Legende.sHShop.batons;

import org.Cry_Legende.sHShop.Cles;
import org.Cry_Legende.sHShop.Son;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * batons.yml, lu d'un bloc et figé : un rechargement en crée un nouveau. Un bâton mal écrit est ignoré avec un
 * avertissement (les autres restent) ; les bâtons déjà donnés d'un id absent ne vendent plus rien.
 */
public final class ConfigBatons {

    private static final List<String> CLES = List.of("multiplicateur", "utilisations", "materiau", "nom", "description", "brillant",
            "modele");

    public final boolean confirmation;
    public final long confirmationMs;
    public final long intervalleMs;
    /** Deux bâtons de même multiplicateur se réunissent dans l'inventaire. */
    public final boolean reunion;
    public final Set<Material> conteneurs;
    public final List<String> protections;
    public final Set<String> mondesInterdits;
    public final String journalFichier;
    public final int journalObjets;
    /** Comment SH3DItems les montre. */
    final Affichage3D affichage;
    /** Matériaux lus pour reconnaître un bâton : ceux des bâtons et ceux de anciens-materiaux. */
    public final Set<Material> materiaux;
    private final Map<String, Baton> batons;
    private final ConfigurationSection racine;

    /** Les blocs d'une famille du jeu (« #minecraft:copper_chests »), vide si elle n'existe pas. */
    public static Set<Material> famille(String nom) {
        NamespacedKey cle = NamespacedKey.fromString(nom.strip().substring(1).toLowerCase(Locale.ROOT));
        Tag<Material> tag = cle == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, cle, Material.class);
        return tag == null ? Set.of() : tag.getValues();
    }

    private ConfigBatons(ConfigurationSection c, Logger log, Consumer<String> avert, Predicate<Material> objet, Predicate<Material> bloc,
                         Function<String, Set<Material>> familles) {
        this.confirmation = c.getBoolean("confirmation.actif", true);
        this.confirmationMs = Math.max(1, c.getLong("confirmation.delai-secondes", 10)) * 1000L;
        this.intervalleMs = Math.max(0, c.getLong("intervalle-ms", 150));
        this.racine = c;
        this.reunion = c.getBoolean("reunir.actif", true);
        Set<Material> cont = EnumSet.noneOf(Material.class);
        for (String nom : c.getStringList("conteneurs")) {
            if (nom.strip().startsWith("#")) {
                Set<Material> blocs = familles.apply(nom);
                if (blocs.isEmpty()) {
                    avert.accept("batons.yml, conteneurs : la famille de blocs « " + nom + " » n'existe pas dans le jeu.");
                }
                blocs.stream().filter(bloc).forEach(cont::add);
                continue;
            }
            Material m = NomsJeu.materiau(nom, log, "batons.yml (conteneurs)");
            if (m != null && bloc.test(m)) {
                cont.add(m);
            }
        }
        this.conteneurs = Collections.unmodifiableSet(cont);
        this.protections = List.copyOf(c.getStringList("protections"));
        this.mondesInterdits = Set.copyOf(c.getStringList("mondes-interdits"));
        this.journalFichier = c.getString("journal.fichier", "batons").strip();
        this.journalObjets = Math.clamp(c.getInt("journal.objets-max", 6), 1, 50);
        this.affichage = Affichage3D.lire(c);

        Map<String, Baton> lus = new LinkedHashMap<>();
        Set<Material> mats = EnumSet.noneOf(Material.class);
        ConfigurationSection s = c.getConfigurationSection("batons");
        if (s != null) {
            for (String cle : s.getKeys(false)) {
                ConfigurationSection b = s.getConfigurationSection(cle);
                String id = cle.strip().toLowerCase(Locale.ROOT);
                if (b == null) {
                    avert.accept("batons.yml : bâton « " + cle + " » illisible (une section est attendue), ignoré");
                    continue;
                }
                if (lus.containsKey(id)) {
                    avert.accept("batons.yml : bâton « " + cle + " » écrit deux fois, le second est ignoré");
                    continue;
                }
                String ou = "batons.yml (batons." + cle + ")";
                Cles.verifier(b, CLES, ou, avert);
                Material m = NomsJeu.materiau(b.getString("materiau", "GOLDEN_HOE"), log, "batons.yml (batons." + cle + ".materiau)");
                if (m == null || !objet.test(m)) {
                    avert.accept("batons.yml : bâton « " + cle + " » sans matériau valide, ignoré");
                    continue;
                }
                double mult = Cles.nombre(b, "multiplicateur", 1.0, ou, avert);
                int util = (int) Cles.nombre(b, "utilisations", 0, ou, avert);
                if (!(mult > 0) || !Double.isFinite(mult) || util < 1) {
                    avert.accept("batons.yml : bâton « " + cle + " » : multiplicateur > 0 et utilisations ≥ 1 attendus, ignoré");
                    continue;
                }
                String modele = b.getString("modele", "").strip();
                if (!modele.isEmpty() && NamespacedKey.fromString(modele.toLowerCase(Locale.ROOT)) == null) {
                    avert.accept("batons.yml : bâton « " + cle + " » : modèle illisible « " + modele + " », sans modèle");
                    modele = "";
                }
                List<String> description = b.isList("description") ? b.getStringList("description") : List.of();
                lus.put(id, new Baton(id, m, b.getString("nom", id), description, b.getBoolean("brillant", true), modele, mult, util));
                mats.add(m);
            }
        }
        for (String nom : c.getStringList("anciens-materiaux")) {
            Material m = NomsJeu.materiau(nom, log, "batons.yml (anciens-materiaux)");
            if (m != null && objet.test(m)) {
                mats.add(m);
            }
        }
        this.batons = Collections.unmodifiableMap(lus);
        this.materiaux = Collections.unmodifiableSet(mats);
    }

    /** {@code objet} : matériau qui peut être un objet tenu ; {@code bloc} : matériau qui peut être un bloc posé. */
    public static ConfigBatons lire(ConfigurationSection c, Logger log, Consumer<String> avert, Predicate<Material> objet,
                                    Predicate<Material> bloc, Function<String, Set<Material>> familles) {
        return new ConfigBatons(c, log, avert, objet, bloc, familles);
    }

    /** Le son de deux bâtons réunis. À lire une fois le serveur là : il cherche ce son dans le jeu. */
    Son sonReunion(Logger log) {
        return Son.lire(racine, "reunir", log);
    }

    /** Le bâton de cet id (sans tenir compte des majuscules), ou null. */
    public Baton baton(String id) {
        return id == null ? null : batons.get(id.strip().toLowerCase(Locale.ROOT));
    }

    public List<Baton> tous() {
        return new ArrayList<>(batons.values());
    }
}
