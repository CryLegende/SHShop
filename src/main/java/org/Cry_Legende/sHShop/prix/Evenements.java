package org.Cry_Legende.sHShop.prix;

import org.Cry_Legende.sHShop.Cles;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Évènements de prix (evenements.yml) : un pourcentage sur l'achat et la vente de leurs cibles (catégories, articles,
 * matériaux, tags d'objets) pendant leurs dates, qui peuvent revenir tous les N jours, ou quand le staff (ou un autre
 * plugin, par commande) les lance à la main. Les lancements et arrêts à la main sont gardés à part (données) et
 * survivent au redémarrage.
 */
public final class Evenements {

    public static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final long JOUR = 86_400_000L;
    private static final List<String> CLES = List.of("nom", "cibles", "achat", "vente", "debut", "fin", "repetition", "commandes-debut",
            "commandes-fin", "icone", "description", "resume", "plafond", "sans-bonus");

    /**
     * Un évènement : multiplicateurs (1 = sans effet), dates en ms (début MIN / fin MAX quand absentes), répétition en
     * jours (0 = une seule fois, les dates suivantes se calculent à la même heure locale du fuseau), commandes lancées
     * par la console quand il commence et quand il finit.
     */
    public record EvenementPrix(String id, String nom, Set<String> categories, Set<String> articles, Set<Material> materiaux,
                                double achat, double vente, long debut, long fin, boolean date, int repetition, ZoneId fuseau,
                                List<String> commandesDebut, List<String> commandesFin, Material icone, String description,
                                String resume, double plafond, Set<String> sansBonus) {

        public EvenementPrix(String id, String nom, Set<String> categories, Set<String> articles, Set<Material> materiaux,
                             double achat, double vente, long debut, long fin, boolean date) {
            this(id, nom, categories, articles, materiaux, achat, vente, debut, fin, date, 0, ZoneOffset.UTC, List.of(), List.of());
        }

        public EvenementPrix(String id, String nom, Set<String> categories, Set<String> articles, Set<Material> materiaux,
                             double achat, double vente, long debut, long fin, boolean date, int repetition, ZoneId fuseau,
                             List<String> commandesDebut, List<String> commandesFin) {
            this(id, nom, categories, articles, materiaux, achat, vente, debut, fin, date, repetition, fuseau, commandesDebut,
                    commandesFin, null, "", "", 0, Set.of());
        }

        /** Le même évènement avec un plafond de bonus par joueur et des canaux sans bonus (tests, commandes). */
        public EvenementPrix avecPlafond(double plafond, Set<String> sansBonus) {
            return new EvenementPrix(id, nom, categories, articles, materiaux, achat, vente, debut, fin, date, repetition, fuseau,
                    commandesDebut, commandesFin, icone, description, resume, plafond, Set.copyOf(sansBonus));
        }

        /** Un plafond de bonus par joueur et par période (0 = sans plafond). */
        public boolean plafonne() {
            return plafond > 0;
        }

        /** Les ventes de ce canal n'ont pas le bonus de l'évènement (vente automatique des coffres...). */
        public boolean sansBonus(String canal) {
            return canal != null && sansBonus.contains(canal);
        }

        /** Pourcentage sans signe (« 40 % »), d'un multiplicateur. */
        public static String pourcentSansSigne(double multiplicateur) {
            return Math.abs(Math.round((multiplicateur - 1) * 100)) + " %";
        }

        /** Un texte de l'évènement ({vente} et {achat} = pourcentages sans signe). */
        public String texte(String modele) {
            return modele.replace("{vente}", pourcentSansSigne(vente)).replace("{achat}", pourcentSansSigne(achat));
        }

        public boolean cible(Article a) {
            return categories.contains(a.categorie) || articles.contains(a.cle) || materiaux.contains(a.materiau);
        }

        /** Pourcentage affiché (« +20 % »), d'un multiplicateur. */
        public static String pourcent(double multiplicateur) {
            long p = Math.round((multiplicateur - 1) * 100);
            return (p > 0 ? "+" : "") + p + " %";
        }
    }

    /** Lancé (marche = vrai) ou arrêté à la main, jusqu'à « jusqua » en ms (0 = sans fin). */
    public record Forcage(boolean marche, long jusqua) {
    }

    /** Le fichier n'a pas pu être lu : aucun évènement, mais ceux en cours ne sont pas finis pour autant (plafonds, lancements). */
    public static final Evenements INCONNUS = new Evenements(List.of());

    private final List<EvenementPrix> liste;
    private final Map<String, EvenementPrix> parId;

    public Evenements(List<EvenementPrix> liste) {
        this.liste = List.copyOf(liste);
        Map<String, EvenementPrix> m = new LinkedHashMap<>();
        for (EvenementPrix e : liste) {
            m.put(e.id(), e);
        }
        this.parId = Map.copyOf(m);
    }

    /**
     * Lit la section « evenements » ; {@code tags} donne les matériaux d'un tag (« #minecraft:logs »), vide s'il est inconnu.
     */
    public static Evenements lire(ConfigurationSection racine, ZoneId fuseau, Function<String, Set<Material>> tags, Consumer<String> avertir) {
        List<EvenementPrix> out = new ArrayList<>();
        ConfigurationSection s = racine == null ? null : racine.getConfigurationSection("evenements");
        if (s != null) {
            for (String brut : s.getKeys(false)) {
                ConfigurationSection e = s.getConfigurationSection(brut);
                String ou = "evenements.yml (" + brut + ")";
                if (e == null) {
                    avertir.accept(ou + " : section attendue");
                    continue;
                }
                Cles.verifier(e, CLES, ou, avertir);
                ConfigurationSection cibles = e.getConfigurationSection("cibles");
                if (cibles != null) {
                    Cles.verifier(cibles, List.of("categories", "articles", "materiaux", "tags"), ou + " cibles", avertir);
                }
                String id = brut.toLowerCase(Locale.ROOT);
                Set<String> categories = minuscules(e.getStringList("cibles.categories"));
                Set<String> articles = minuscules(e.getStringList("cibles.articles"));
                Set<Material> materiaux = new HashSet<>();
                for (String nom : e.getStringList("cibles.materiaux")) {
                    Material m = Material.matchMaterial(nom.strip());
                    if (m == null) {
                        avertir.accept(ou + " : objet inconnu « " + nom + " »");
                    } else {
                        materiaux.add(m);
                    }
                }
                for (String tag : e.getStringList("cibles.tags")) {
                    Set<Material> t = tags.apply(tag.strip());
                    if (t.isEmpty()) {
                        avertir.accept(ou + " : tag d'objets inconnu ou vide « " + tag + " »");
                    }
                    materiaux.addAll(t);
                }
                Long debutLu = date(e.getString("debut", ""), fuseau, ou + " debut", avertir);
                Long finLue = date(e.getString("fin", ""), fuseau, ou + " fin", avertir);
                // une date illisible coupe les deux : sans sa vraie fin, l'évènement ne s'arrêterait jamais
                long debut = debutLu == null || finLue == null ? Long.MIN_VALUE : debutLu;
                long fin = debutLu == null || finLue == null ? Long.MIN_VALUE : finLue;
                if (debut != Long.MIN_VALUE && fin != Long.MIN_VALUE && fin <= debut) {
                    avertir.accept(ou + " : la fin est avant le début, il n'aura pas lieu");
                }
                boolean dates = debut != Long.MIN_VALUE || fin != Long.MIN_VALUE;
                int repetition = Math.max(0, (int) Cles.nombre(e, "repetition", 0, ou, avertir));
                if (repetition > 0) {
                    if (debut == Long.MIN_VALUE || fin == Long.MIN_VALUE || fin <= debut) {
                        avertir.accept(ou + " : « repetition » demande un début et une fin (fin après le début), ignorée");
                        repetition = 0;
                    } else if (fin - debut > repetition * JOUR) {
                        avertir.accept(ou + " : la période dure plus que « repetition » (" + repetition + " jours), ignorée");
                        repetition = 0;
                    }
                }
                Material icone = null;
                String nomIcone = e.getString("icone", "");
                if (!nomIcone.isBlank()) {
                    icone = Material.matchMaterial(nomIcone.strip());
                    // isItem se lit au registre du jeu : contrôlé à la pose du bouton (MenuPrincipal)
                    if (icone == null) {
                        avertir.accept(ou + " : icône inconnue « " + nomIcone + " »");
                        icone = null;
                    }
                }
                double plafond = Cles.nombre(e, "plafond", 0, ou, avertir);
                if (!(plafond >= 0) || !Double.isFinite(plafond)) {
                    avertir.accept(ou + " : « plafond » doit être un nombre positif ou 0, ignoré");
                    plafond = 0;
                }
                out.add(new EvenementPrix(id, e.getString("nom", id), Set.copyOf(categories), Set.copyOf(articles), Set.copyOf(materiaux),
                        Math.max(0, 1 + Cles.nombre(e, "achat", 0, ou, avertir) / 100.0),
                        Math.max(0, 1 + Cles.nombre(e, "vente", 0, ou, avertir) / 100.0),
                        debut == Long.MIN_VALUE ? Long.MIN_VALUE : debut, fin == Long.MIN_VALUE ? Long.MAX_VALUE : fin, dates,
                        repetition, fuseau, commandes(e.getStringList("commandes-debut")), commandes(e.getStringList("commandes-fin")),
                        icone, e.getString("description", ""), e.getString("resume", ""), plafond,
                        Set.copyOf(minuscules(e.getStringList("sans-bonus")))));
            }
        }
        return new Evenements(out);
    }

    private static Set<String> minuscules(List<String> l) {
        Set<String> out = new HashSet<>();
        for (String s : l) {
            out.add(s.strip().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    /** Commandes sans « / » de tête, lignes vides retirées. */
    private static List<String> commandes(List<String> l) {
        List<String> out = new ArrayList<>();
        for (String c : l) {
            String s = c == null ? "" : c.strip();
            while (s.startsWith("/")) {
                s = s.substring(1);
            }
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return List.copyOf(out);
    }

    /** La date écrite en ms, Long.MIN_VALUE sans date, null (signalé) si elle est illisible. */
    private static Long date(String texte, ZoneId fuseau, String ou, Consumer<String> avertir) {
        if (texte == null || texte.isBlank()) {
            return Long.MIN_VALUE;
        }
        try {
            return LocalDateTime.parse(texte.strip(), FORMAT).atZone(fuseau).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            avertir.accept(ou + " : date illisible « " + texte + " » (écrire comme 2026-12-24 18:00) : en attendant, il ne se lance"
                    + " qu'à la main");
            return null;
        }
    }

    public List<EvenementPrix> liste() {
        return liste;
    }

    public EvenementPrix evenement(String id) {
        return id == null ? null : parId.get(id.toLowerCase(Locale.ROOT));
    }

    /**
     * Période datée en cours ou à venir ({début, fin} en ms) : la seule pour un évènement sans répétition, sinon celle
     * qui contient {@code maintenant} ou la suivante. Null s'il n'a pas de dates ou si elles sont passées.
     */
    public static long[] fenetre(EvenementPrix e, long maintenant) {
        if (!e.date()) {
            return null;
        }
        if (e.repetition() <= 0) {
            return e.fin() > maintenant ? new long[]{e.debut(), e.fin()} : null;
        }
        LocalDateTime d0 = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.debut()), e.fuseau());
        LocalDateTime f0 = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.fin()), e.fuseau());
        long periode = e.repetition() * JOUR;
        long k = Math.max(0, Math.floorDiv(maintenant - e.debut(), periode) - 1);
        for (long i = k; i < k + 4; i++) {
            long jours = i * e.repetition();
            long fin = f0.plusDays(jours).atZone(e.fuseau()).toInstant().toEpochMilli();
            if (fin > maintenant) {
                return new long[]{d0.plusDays(jours).atZone(e.fuseau()).toInstant().toEpochMilli(), fin};
            }
        }
        return null;
    }

    /** Fin de la période datée qui contient {@code maintenant}, ou 0 si l'évènement n'est pas dans ses dates. */
    public static long finEnCours(EvenementPrix e, long maintenant) {
        long[] f = fenetre(e, maintenant);
        return f != null && maintenant >= f[0] && f[1] != Long.MAX_VALUE ? f[1] : 0;
    }

    /** Actif maintenant : un forçage en cours décide, sinon ses dates. */
    public static boolean actif(EvenementPrix e, Map<String, Forcage> forcages, long maintenant) {
        Forcage f = forcages.get(e.id());
        if (f != null && (f.jusqua() == 0 || maintenant < f.jusqua())) {
            return f.marche();
        }
        long[] p = fenetre(e, maintenant);
        return p != null && maintenant >= p[0] && maintenant < p[1];
    }

    /** Les évènements actifs maintenant. */
    public List<EvenementPrix> actifs(Map<String, Forcage> forcages, long maintenant) {
        List<EvenementPrix> out = new ArrayList<>();
        for (EvenementPrix e : liste) {
            if (actif(e, forcages, maintenant)) {
                out.add(e);
            }
        }
        return out;
    }

    /** Prochain instant où un évènement commence ou finit (dates, répétitions ou forçages), ou Long.MAX_VALUE. */
    public long prochainChangement(Map<String, Forcage> forcages, long maintenant) {
        long p = Long.MAX_VALUE;
        for (EvenementPrix e : liste) {
            long[] f = fenetre(e, maintenant);
            if (f != null) {
                if (f[0] > maintenant) {
                    p = Math.min(p, f[0]);
                }
                if (f[1] > maintenant) {
                    p = Math.min(p, f[1]);
                }
            }
        }
        for (Forcage f : forcages.values()) {
            if (f.jusqua() > maintenant) {
                p = Math.min(p, f.jusqua());
            }
        }
        return p;
    }

    /** Forçages à garder : retire ceux qui sont finis ou dont l'évènement n'existe plus. */
    public Map<String, Forcage> nettoyer(Map<String, Forcage> forcages, long maintenant) {
        Map<String, Forcage> out = new ConcurrentHashMap<>();
        forcages.forEach((id, f) -> {
            if (parId.containsKey(id) && (f.jusqua() == 0 || f.jusqua() > maintenant)) {
                out.put(id, f);
            }
        });
        return out;
    }
}
