package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.bukkit.permissions.Permissible;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Ce qu'on dit d'un évènement de prix au joueur, d'un seul endroit : bouton du menu principal, lignes des catégories,
 * placeholders (Jake). Jetons {evenement-…} pour l'évènement en cours, {prochain-…} pour le prochain. Les mots sont dans
 * messages.yml (section evenement).
 */
public final class JetonsEvenement {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");

    private final SHShop plugin;

    JetonsEvenement(SHShop plugin) {
        this.plugin = plugin;
    }

    private Textes t() {
        return plugin.textes();
    }

    /** Le premier évènement actif, ou null. */
    public Evenements.EvenementPrix premierActif() {
        List<Evenements.EvenementPrix> a = plugin.prix().etat().actifs;
        return a.isEmpty() ? null : a.getFirst();
    }

    /** Les articles que l'évènement change pour ce joueur (null : sans contrôle de droits), dans l'ordre du catalogue. */
    public List<Article> articles(Evenements.EvenementPrix e, Permissible joueur) {
        EtatPrix etat = plugin.prix().etat();
        boolean vente = Math.abs(e.vente() - 1) > 1e-9;
        boolean achat = Math.abs(e.achat() - 1) > 1e-9;
        List<Article> out = new ArrayList<>();
        for (Article a : etat.catalogue.articles()) {
            if (e.cible(a) && a.autorise(joueur) && ((vente && a.vendable()) || (achat && a.achetable()))) {
                out.add(a);
            }
        }
        return out;
    }

    /** L'évènement change-t-il au moins un article de cette catégorie ? */
    public boolean toucheCategorie(Evenements.EvenementPrix e, String categorie) {
        if (e.categories().contains(categorie)) {
            return true;
        }
        for (Article a : plugin.prix().etat().catalogue.articles()) {
            if (categorie.equals(a.categorie) && e.cible(a)) {
                return true;
            }
        }
        return false;
    }

    /** « se vendent 40 % plus cher », « coûtent 15 % moins cher » (messages evenement.effet-*). */
    public String effet(Evenements.EvenementPrix e) {
        boolean vente = Math.abs(e.vente() - 1) > 1e-9;
        boolean achat = Math.abs(e.achat() - 1) > 1e-9;
        String v = Evenements.EvenementPrix.pourcentSansSigne(e.vente());
        String a = Evenements.EvenementPrix.pourcentSansSigne(e.achat());
        String sensV = t().texte(e.vente() > 1 ? "evenement.plus" : "evenement.moins");
        String sensA = t().texte(e.achat() > 1 ? "evenement.plus" : "evenement.moins");
        if (vente && achat) {
            return t().texte("evenement.effet-les-deux", "vente", v, "achat", a, "sens-vente", sensV, "sens-achat", sensA);
        }
        if (vente) {
            return t().texte("evenement.effet-vente", "vente", v, "sens", sensV);
        }
        return achat ? t().texte("evenement.effet-achat", "achat", a, "sens", sensA) : "";
    }

    /** « +40 % à la vente », « -15 % à l'achat » (messages evenement.court-*). */
    public String court(Evenements.EvenementPrix e) {
        boolean vente = Math.abs(e.vente() - 1) > 1e-9;
        boolean achat = Math.abs(e.achat() - 1) > 1e-9;
        if (vente && achat) {
            return t().texte("evenement.court-les-deux", "vente", Evenements.EvenementPrix.pourcent(e.vente()),
                    "achat", Evenements.EvenementPrix.pourcent(e.achat()));
        }
        if (vente) {
            return t().texte("evenement.court-vente", "vente", Evenements.EvenementPrix.pourcent(e.vente()));
        }
        return achat ? t().texte("evenement.court-achat", "achat", Evenements.EvenementPrix.pourcent(e.achat())) : "";
    }

    /** « dimanche minuit », « samedi à 18:00 », « le 24/12 à 18:00 » (plus de 6 jours) ; vide sans fin. */
    public String moment(long ms) {
        if (ms <= 0 || ms == Long.MAX_VALUE) {
            return "";
        }
        ZoneId z = plugin.reglages().fuseau;
        ZonedDateTime d = Instant.ofEpochMilli(ms).atZone(z);
        boolean loin = ms - System.currentTimeMillis() > 6L * 86_400_000L;
        if (d.getHour() == 0 && d.getMinute() == 0) {
            ZonedDateTime veille = d.minusDays(1);
            return loin ? t().texte("evenement.date-minuit", "date", DATE.format(veille))
                    : t().texte("evenement.jour-minuit", "jour", JOUR.format(veille));
        }
        return loin ? t().texte("evenement.date-heure", "date", DATE.format(d), "heure", HEURE.format(d))
                : t().texte("evenement.jour-heure", "jour", JOUR.format(d), "heure", HEURE.format(d));
    }

    /** « 1 j 4 h », « 3 h 20 min », « 12 min » ; vide sans fin. */
    public String duree(long ms) {
        if (ms <= 0 || ms >= Long.MAX_VALUE / 2) {
            return "";
        }
        long minutes = Math.max(1, (ms + 59_999) / 60_000);
        long j = minutes / 1440;
        long h = (minutes % 1440) / 60;
        long m = minutes % 60;
        if (j > 0) {
            return t().texte("evenement.duree-jours", "j", String.valueOf(j), "h", String.valueOf(h));
        }
        if (h > 0) {
            return t().texte("evenement.duree-heures", "h", String.valueOf(h), "m", String.valueOf(m));
        }
        return t().texte("evenement.duree-minutes", "m", String.valueOf(m));
    }

    /** Fin de la période en cours (ms), ou 0. */
    public long fin(Evenements.EvenementPrix e) {
        return plugin.finEvenement(e, System.currentTimeMillis());
    }

    /** Jetons {evenement-…} d'un évènement actif pour ce joueur (null : sans bonus personnel). */
    public Map<String, String> actif(Evenements.EvenementPrix e, UUID joueur, Permissible droits) {
        Map<String, String> m = new LinkedHashMap<>();
        long fin = fin(e);
        long maintenant = System.currentTimeMillis();
        m.put("evenement", e.nom());
        m.put("evenement-description", e.texte(e.description()));
        m.put("evenement-resume", e.texte(e.resume()));
        m.put("evenement-effet", effet(e));
        m.put("evenement-court", court(e));
        m.put("evenement-fin", moment(fin));
        m.put("evenement-reste", fin > maintenant ? duree(fin - maintenant) : "");
        m.put("evenement-objets", String.valueOf(articles(e, droits).size()));
        m.put("evenement-plafond", e.plafonne() ? Montants.nombre(e.plafond()) : "");
        double touche = plugin.bonus().touche(joueur, e);
        m.put("evenement-bonus", joueur == null ? "" : Montants.nombre(touche));
        boolean atteint = e.plafonne() && joueur != null && touche >= e.plafond() - 0.004;
        m.put("evenement-plafond-atteint", atteint ? t().texte("evenement.plafond-atteint") : "");
        m.put("evenement-plafond-reste", e.plafonne() && joueur != null && !atteint ? Montants.nombre(e.plafond() - touche) : "");
        List<String> notes = new ArrayList<>();
        for (String canal : e.sansBonus()) {
            String n = t().texte("evenement.sans-bonus." + canal);
            if (!n.isEmpty()) {
                notes.add(n);
            }
        }
        m.put("evenement-sans-bonus", String.join(" ", notes));
        return m;
    }

    /** Le prochain évènement daté qui n'a pas encore commencé, et son début ; null s'il n'y en a pas. */
    public Map.Entry<Evenements.EvenementPrix, Long> prochain() {
        long maintenant = System.currentTimeMillis();
        Evenements.EvenementPrix meilleur = null;
        long debut = Long.MAX_VALUE;
        for (Evenements.EvenementPrix e : plugin.fichiers().evenements().liste()) {
            long[] f = Evenements.fenetre(e, maintenant);
            if (f != null && f[0] > maintenant && f[0] < debut) {
                Evenements.Forcage fo = plugin.forcages().etat().get(e.id());
                if (fo != null && !fo.marche() && (fo.jusqua() == 0 || fo.jusqua() > f[0])) {
                    continue;
                }
                meilleur = e;
                debut = f[0];
            }
        }
        return meilleur == null ? null : Map.entry(meilleur, debut);
    }

    /** Jetons {prochain-…} du prochain évènement (vides s'il n'y en a pas). */
    public Map<String, String> prochainJetons() {
        Map<String, String> m = new LinkedHashMap<>();
        Map.Entry<Evenements.EvenementPrix, Long> p = prochain();
        Evenements.EvenementPrix e = p == null ? null : p.getKey();
        m.put("prochain", e == null ? "" : e.nom());
        m.put("prochain-description", e == null ? "" : e.texte(e.description()));
        m.put("prochain-effet", e == null ? "" : effet(e));
        m.put("prochain-debut", e == null ? "" : debut(p.getValue()));
        m.put("prochain-dans", e == null ? "" : duree(p.getValue() - System.currentTimeMillis()));
        return m;
    }

    /** « samedi 26/12 », « samedi 26/12 à 18:00 ». */
    private String debut(long ms) {
        ZonedDateTime d = Instant.ofEpochMilli(ms).atZone(plugin.reglages().fuseau);
        return d.getHour() == 0 && d.getMinute() == 0
                ? t().texte("evenement.debut-jour", "jour", JOUR.format(d), "date", DATE.format(d))
                : t().texte("evenement.debut-heure", "jour", JOUR.format(d), "date", DATE.format(d), "heure", HEURE.format(d));
    }

    /**
     * Remplace les jetons {cle} d'une ligne ; null si la ligne contient un jeton vide (la ligne disparaît, comme dans
     * lore-article).
     */
    public static String ligne(String modele, Map<String, String> jetons) {
        String l = modele;
        for (Map.Entry<String, String> j : jetons.entrySet()) {
            String cle = "{" + j.getKey() + "}";
            if (l.contains(cle)) {
                if (j.getValue() == null || j.getValue().isEmpty()) {
                    return null;
                }
                l = l.replace(cle, j.getValue());
            }
        }
        return l;
    }
}
