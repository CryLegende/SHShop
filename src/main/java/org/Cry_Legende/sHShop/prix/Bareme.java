package org.Cry_Legende.sHShop.prix;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Barème des ventes d'un joueur : tranches sur le montant brut vendu dans la journée (tous canaux), chacune avec son taux
 * marginal. Sous la première tranche, une vente rapporte 100 %. Une vente qui franchit un seuil est payée au taux de chaque
 * morceau (comme un impôt par tranches).
 */
public final class Bareme {

    /** À partir de ce montant vendu dans la journée, chaque SHCoin vendu rapporte « taux » (0 à 1). */
    public record Tranche(double aPartirDe, double taux) {
    }

    public static final Bareme COUPE = new Bareme(false, List.of());

    private final boolean actif;
    private final List<Tranche> tranches;

    public Bareme(boolean actif, List<Tranche> tranches) {
        List<Tranche> t = new ArrayList<>(tranches);
        t.sort(Comparator.comparingDouble(Tranche::aPartirDe));
        this.tranches = List.copyOf(t);
        this.actif = actif && !t.isEmpty();
    }

    /** Section « bareme » de config.yml (actif, tranches : liste de {a-partir-de, taux en %}). */
    public static Bareme lire(ConfigurationSection s, Consumer<String> avertir) {
        if (s == null) {
            return COUPE;
        }
        List<Tranche> tranches = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("tranches")) {
            Object de = m.get("a-partir-de");
            Object taux = m.get("taux");
            if (!(de instanceof Number d) || !(taux instanceof Number t) || d.doubleValue() < 0 || t.doubleValue() < 0 || t.doubleValue() > 100) {
                avertir.accept("config.yml (bareme.tranches) : tranche ignorée " + m + " (a-partir-de >= 0, taux de 0 à 100)");
                continue;
            }
            tranches.add(new Tranche(d.doubleValue(), t.doubleValue() / 100.0));
        }
        return new Bareme(s.getBoolean("actif", false), tranches);
    }

    public boolean actif() {
        return actif;
    }

    public List<Tranche> tranches() {
        return tranches;
    }

    /** Ce que rapporte une vente de {@code brut} quand le joueur a déjà vendu {@code avant} aujourd'hui. */
    public double net(double avant, double brut) {
        if (!actif || brut <= 0) {
            return brut;
        }
        double debut = Math.max(0, avant);
        double fin = debut + brut;
        double net = 0;
        double bas = 0;
        double taux = 1.0;
        for (Tranche t : tranches) {
            net += morceau(debut, fin, bas, t.aPartirDe()) * taux;
            bas = t.aPartirDe();
            taux = t.taux();
        }
        net += morceau(debut, fin, bas, Double.POSITIVE_INFINITY) * taux;
        return net;
    }

    /** La tranche en vigueur à ce total (celle du dernier seuil franchi), ou null sous le premier seuil. */
    public Tranche tranche(double total) {
        if (!actif) {
            return null;
        }
        Tranche trouvee = null;
        for (Tranche t : tranches) {
            if (total >= t.aPartirDe()) {
                trouvee = t;
            }
        }
        return trouvee;
    }

    /** Le prochain seuil au-dessus de ce total, ou null. */
    public Tranche suivante(double total) {
        if (!actif) {
            return null;
        }
        for (Tranche t : tranches) {
            if (total < t.aPartirDe()) {
                return t;
            }
        }
        return null;
    }

    private static double morceau(double debut, double fin, double bas, double haut) {
        return Math.max(0, Math.min(fin, haut) - Math.max(debut, bas));
    }
}
