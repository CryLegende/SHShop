package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.Bareme;
import org.Cry_Legende.sHShop.prix.Marche;
import org.Cry_Legende.sHShop.prix.Modificateurs;
import org.Cry_Legende.socle.NomsJeu;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.ZoneId;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/** Réglages de config.yml, lus d'un bloc et figés : un rechargement en crée de nouveaux. */
public final class Reglages {

    public final ConfigurationSection base;
    public final boolean baseActive;
    public final int ecritureSecondes;
    public final int retentionJours;
    public final int retentionJournalJours;
    public final ZoneId fuseau;

    public final Set<GameMode> modesInterdits;
    public final Set<String> mondesInterdits;
    public final Article.Comparaison comparaison;
    public final long intervalleClicMs;

    public final int precisMaximum;
    public final int remplirMaximum;
    public final boolean achatGratuit;
    public final boolean exclureArmure;
    public final boolean exclureMainSecondaire;
    public final boolean venteSousAchat;
    public final int pagesAttenteTicks;
    public final List<NamespacedKey> clesProtegees;

    public final Son sonMenuPrincipal;
    public final Son sonCategorie;
    public final Son sonClic;
    public final Son sonPage;
    public final Son sonVente;
    public final Son sonVenteTout;
    public final Son sonAchat;
    public final Son sonRefus;
    public final Son sonNavigation;
    public final Son sonRachat;

    public final boolean marcheActif;
    public final boolean marcheAchat;
    public final boolean marcheVente;
    public final int marcheSeuil;
    public final int marcheRecalculMinutes;
    public final Marche.Reglage marche;
    public final Set<String> marcheExclusCategories;
    public final Set<String> marcheExclusArticles;

    public final Bareme bareme;
    public final Modificateurs modificateurs;

    public final Set<String> classementCanaux;
    public final int classementTaille;
    public final String classementFormat;
    public final String milliers;
    public final String millions;

    public final int rachatMinutes;
    public final int rachatEntrees;
    public final Set<Material> rachatIgnores;
    public final Set<String> rachatCanaux;

    public final Set<String> compteurMontantCanaux;

    public final boolean depotVenteFermeture;

    public final boolean dialoguesActifs;
    public final int protocoleMinimum;
    public final boolean aveugler;
    public final boolean bedrockParLeChat;
    public final int chatDelaiSecondes;

    public final ConfigurationSection recherche;
    public final int rechercheResultats;

    private Reglages(YamlConfiguration c, Logger log) {
        ConfigurationSection b = c.getConfigurationSection("base-de-donnees");
        this.base = b != null ? b : new MemoryConfiguration();
        this.baseActive = c.getBoolean("base-de-donnees.actif", true);
        this.ecritureSecondes = Math.max(1, c.getInt("base-de-donnees.ecriture-secondes", 5));
        this.retentionJours = Math.max(31, c.getInt("base-de-donnees.retention-jours", 90));
        this.retentionJournalJours = Math.max(1, c.getInt("base-de-donnees.retention-journal-jours", 30));
        ZoneId z;
        try {
            z = ZoneId.of(c.getString("fuseau", "Europe/Paris"));
        } catch (RuntimeException e) {
            log.warning("config.yml (fuseau) : fuseau inconnu, Europe/Paris gardé");
            z = ZoneId.of("Europe/Paris");
        }
        this.fuseau = z;

        Set<GameMode> modes = EnumSet.noneOf(GameMode.class);
        for (String m : c.getStringList("restrictions.modes-interdits")) {
            try {
                modes.add(GameMode.valueOf(m.strip().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                log.warning("config.yml (restrictions.modes-interdits) : mode inconnu « " + m + " »");
            }
        }
        this.modesInterdits = Set.copyOf(modes);
        this.mondesInterdits = Set.copyOf(c.getStringList("restrictions.mondes-interdits"));
        this.comparaison = Article.Comparaison.lire(c.getString("comparaison"), Article.Comparaison.COMPLET, "config.yml (comparaison)",
                log::warning);
        this.intervalleClicMs = Math.max(0, c.getLong("clics.intervalle-ms", 150));

        this.precisMaximum = Math.max(1, c.getInt("achat.quantite-precise-maximum", 2304));
        this.remplirMaximum = Math.max(1, c.getInt("achat.remplir-maximum", 2304));
        this.achatGratuit = c.getBoolean("achat.prix-nul-gratuit", false);
        this.exclureArmure = c.getBoolean("vente.exclure-armure", true);
        this.exclureMainSecondaire = c.getBoolean("vente.exclure-main-secondaire", false);
        this.venteSousAchat = c.getBoolean("vente.jamais-au-dessus-de-l-achat", true);
        this.pagesAttenteTicks = Math.max(0, c.getInt("vente.pages-attente-ticks", 40));
        List<NamespacedKey> cles = new java.util.ArrayList<>();
        for (String k : c.getStringList("vente.jamais-vendus")) {
            NamespacedKey cle = NamespacedKey.fromString(k.strip().toLowerCase(Locale.ROOT));
            if (cle == null) {
                log.warning("config.yml (vente.jamais-vendus) : clé illisible « " + k + " »");
            } else {
                cles.add(cle);
            }
        }
        this.clesProtegees = List.copyOf(cles);

        this.sonMenuPrincipal = Son.lire(c, "sons.menu-principal", log);
        this.sonCategorie = Son.lire(c, "sons.ouverture-categorie", log);
        this.sonClic = Son.lire(c, "sons.clic", log);
        this.sonPage = Son.lire(c, "sons.changement-page", log);
        this.sonVente = Son.lire(c, "sons.vente", log);
        this.sonVenteTout = Son.lire(c, "sons.vente-tout", log);
        this.sonAchat = Son.lire(c, "sons.achat", log);
        this.sonRefus = Son.lire(c, "sons.refus", log);
        this.sonNavigation = Son.lire(c, "sons.navigation", log);
        this.sonRachat = Son.lire(c, "sons.rachat", log);

        this.marcheActif = c.getBoolean("marche.actif", true);
        this.marcheAchat = c.getBoolean("marche.achat", false);
        this.marcheVente = c.getBoolean("marche.vente", true);
        this.marcheSeuil = Math.max(1, c.getInt("marche.seuil-quantite", 16));
        this.marcheRecalculMinutes = Math.max(5, c.getInt("marche.recalcul-minutes", 60));
        int recents = Math.max(1, c.getInt("marche.jours-recents", 7));
        this.marche = new Marche.Reglage(Math.clamp(c.getDouble("marche.amplitude", 10) / 100.0, 0.0, 0.9),
                Math.max(0, c.getDouble("marche.sensibilite", 1.0)), Math.clamp(c.getDouble("marche.lissage", 0.1), 0.0, 1.0),
                Math.max(0, c.getDouble("marche.minimum-reference", 2)), recents,
                Math.max(recents + 1, c.getInt("marche.jours-reference", 30)));
        this.marcheExclusCategories = minuscules(c.getStringList("marche.exclus.categories"));
        this.marcheExclusArticles = minuscules(c.getStringList("marche.exclus.articles"));

        this.bareme = Bareme.lire(c.getConfigurationSection("bareme"), log::warning);
        this.modificateurs = Modificateurs.lire(c, log::warning);

        this.classementCanaux = minuscules(c.getStringList("classement.canaux"));
        this.compteurMontantCanaux = minuscules(c.getStringList("compteur-montant.canaux"));
        this.classementTaille = Math.clamp(c.getInt("classement.taille", 10), 1, 100);
        this.classementFormat = c.getString("classement.format", "");
        this.milliers = c.getString("classement.milliers", "{valeur}k");
        this.millions = c.getString("classement.millions", "{valeur}m");

        this.rachatMinutes = Math.max(1, c.getInt("rachat.duree-minutes", 60));
        this.rachatEntrees = Math.clamp(c.getInt("rachat.entrees-max", 45), 1, 450);
        Set<Material> ignores = EnumSet.noneOf(Material.class);
        for (String nom : c.getStringList("rachat.ignores")) {
            Material m = NomsJeu.materiau(nom, log, "config.yml (rachat.ignores)");
            if (m != null) {
                ignores.add(m);
            }
        }
        this.rachatIgnores = Set.copyOf(ignores);
        this.rachatCanaux = minuscules(c.getStringList("rachat.canaux"));

        this.depotVenteFermeture = c.getBoolean("depot.vendre-a-la-fermeture", true);

        this.dialoguesActifs = c.getBoolean("dialogues.actifs", true);
        this.protocoleMinimum = c.getInt("dialogues.protocole-minimum", 771);
        this.aveugler = c.getBoolean("dialogues.aveugler-pendant-dialogues", true);
        this.bedrockParLeChat = c.getBoolean("dialogues.bedrock-par-le-chat", true);
        this.chatDelaiSecondes = Math.max(5, c.getInt("dialogues.chat-delai-secondes", 30));

        ConfigurationSection r = c.getConfigurationSection("recherche");
        this.recherche = r != null ? r : new MemoryConfiguration();
        this.rechercheResultats = Math.clamp(c.getInt("recherche.resultats-max", 45), 1, 270);
    }

    public static Reglages lire(YamlConfiguration c, Logger log) {
        return new Reglages(c, log);
    }

    private static Set<String> minuscules(List<String> l) {
        Set<String> out = new HashSet<>();
        for (String s : l) {
            out.add(s.strip().toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(out);
    }
}
