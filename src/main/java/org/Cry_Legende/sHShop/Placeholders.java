package org.Cry_Legende.sHShop;

import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.donnees.Classement;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Evenements;
import org.Cry_Legende.sHShop.prix.Marche;
import org.Cry_Legende.sHShop.prix.MoteurPrix;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Les placeholders %shshop_…%, tous calculés en mémoire (jamais de base). Servent à PlaceholderAPI et, directement, aux
 * menus de la boutique : ils marchent dans les menus même sans PlaceholderAPI.
 */
public final class Placeholders {

    private final SHShop plugin;

    Placeholders(SHShop plugin) {
        this.plugin = plugin;
    }

    /** La valeur de %shshop_<params>%, ou null si le placeholder n'existe pas. */
    public String valeur(OfflinePlayer joueur, String params) {
        String p = params.toLowerCase(Locale.ROOT);
        Player en = joueur == null ? null : joueur.getPlayer();
        switch (p) {
            case "ventes" -> {
                return joueur == null ? "0" : String.valueOf(plugin.compteur().ventes(joueur.getUniqueId()));
            }
            case "ventes_montant" -> {
                return joueur == null ? "0" : String.valueOf((long) Math.floor(plugin.compteur().montant(joueur.getUniqueId())));
            }
            case "ventes_jour" -> {
                return joueur == null ? "0" : Montants.nombre(plugin.totaux().net(joueur.getUniqueId()));
            }
            case "evenement" -> {
                return evenement();
            }
            default -> {
            }
        }
        if (p.startsWith("evenement_")) {
            return evenementDetail(joueur, en, p.substring(10));
        }
        if (p.startsWith("prix_vente_") || p.startsWith("prix_achat_") || p.startsWith("cours_")) {
            boolean cours = p.startsWith("cours_");
            boolean vente = p.startsWith("prix_vente_");
            Material m = Material.matchMaterial(p.substring(cours ? 6 : 11));
            if (m == null) {
                return "";
            }
            MoteurPrix moteur = plugin.prix();
            EtatPrix e = moteur.etat();
            Article a = vente || cours ? e.catalogue.premierVendable(m) : e.catalogue.premierAchetable(m);
            if (a == null) {
                return "";
            }
            if (cours) {
                return cours(e.indice(a));
            }
            double[] mods = moteur.modificateurs(en);
            // prix du joueur : prix normal une fois son plafond d'évènement atteint
            boolean bonus = joueur == null || plugin.bonus().possible(joueur.getUniqueId(), e, a);
            double v = vente ? moteur.vente(e, a, mods, bonus) : moteur.achat(e, a, mods, bonus);
            return v < 0 ? "" : Montants.nombre(v);
        }
        if (p.startsWith("top_")) {
            String reste = p.substring(4);
            int us = reste.indexOf('_');
            String quoi = us < 0 ? "" : reste.substring(us + 1);
            int rang;
            try {
                rang = Integer.parseInt(us < 0 ? reste : reste.substring(0, us));
            } catch (NumberFormatException ex) {
                return null;
            }
            Reglages r = plugin.reglages();
            if (rang < 1 || rang > r.classementTaille) {
                return "";
            }
            List<Classement.Entree> top = plugin.classement().top(r.classementTaille);
            if (top.size() < rang) {
                return "";
            }
            Classement.Entree t = top.get(rang - 1);
            return switch (quoi) {
                case "" -> Textes.remplacer(r.classementFormat, "rang", String.valueOf(rang), "nom", plugin.noms().francais(t.materiau()),
                        "quantite", abrege(t.quantite()), "montant", abrege(t.montant()));
                case "nom" -> plugin.noms().francais(t.materiau());
                case "quantite" -> Montants.nombre(t.quantite());
                case "montant" -> Montants.nombre(t.montant());
                default -> null;
            };
        }
        return null;
    }

    /** Noms des évènements de prix actifs, séparés par une virgule. */
    public String evenement() {
        List<Evenements.EvenementPrix> actifs = plugin.prix().etat().actifs;
        if (actifs.isEmpty()) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (Evenements.EvenementPrix e : actifs) {
            if (!b.isEmpty()) {
                b.append("&7, ");
            }
            b.append(e.nom());
        }
        return b.toString();
    }

    /**
     * Le premier évènement de prix actif, pour ce joueur : description, resume, effet, fin (« dimanche minuit »), reste
     * (« 3 h 20 min »), fin_minutes (nombre), bonus (touché pendant la période), plafond, plafond_reste. Vide sans évènement
     * en cours. Sert aux phrases de Jake et aux autres plugins.
     */
    private String evenementDetail(OfflinePlayer joueur, Player en, String quoi) {
        Evenements.EvenementPrix e = plugin.jetons().premierActif();
        if (e == null) {
            return "";
        }
        if (quoi.equals("fin_minutes")) {
            long fin = plugin.jetons().fin(e);
            long reste = fin - System.currentTimeMillis();
            return fin <= 0 || fin == Long.MAX_VALUE || reste <= 0 ? "" : String.valueOf((reste + 59_999) / 60_000);
        }
        java.util.Map<String, String> j = plugin.jetons().actif(e, joueur == null ? null : joueur.getUniqueId(), en);
        String v = j.get("evenement-" + quoi.replace('_', '-'));
        return v;
    }

    /** « +6 % », « -3 % », « 0 % ». */
    public static String cours(double indice) {
        int p = Marche.pourcent(indice);
        return (p > 0 ? "+" : "") + p + " %";
    }

    /** 950, « 12,5k », « 3,2m » (formats de classement.milliers et classement.millions). */
    String abrege(double n) {
        Reglages r = plugin.reglages();
        if (n >= 1_000_000) {
            return r.millions.replace("{valeur}", String.format(Locale.FRANCE, "%.1f", n / 1_000_000));
        }
        if (n >= 1_000) {
            return r.milliers.replace("{valeur}", String.format(Locale.FRANCE, "%.1f", n / 1_000));
        }
        return Montants.nombre(n);
    }

    /**
     * Remplace %shshop_…% puis, si PlaceholderAPI est là, ses placeholders, dans un texte de menu. Ceux qui n'ont pas de valeur s'y
     * lisent « invalide » en rouge.
     */
    public String appliquer(Player joueur, String texte) {
        String t = texte;
        int i = t.indexOf("%shshop_");
        while (i >= 0) {
            int fin = t.indexOf('%', i + 8);
            if (fin < 0) {
                break;
            }
            String v = valeur(joueur, t.substring(i + 8, fin));
            if (v == null) {
                i = t.indexOf("%shshop_", fin + 1);
                continue;
            }
            t = t.substring(0, i) + v + t.substring(fin + 1);
            i = t.indexOf("%shshop_", i + v.length());
        }
        if (plugin.papi() && t.indexOf('%') >= 0) {
            try {
                t = LienPapi.remplir(joueur, t);
            } catch (RuntimeException | LinkageError e) {
                // PlaceholderAPI en panne : le texte reste tel quel
            }
        }
        return t;
    }
}
