package org.Cry_Legende.sHShop.donnees;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Bonus touché par chaque joueur pendant une période d'un évènement de prix (donnees/primes.yml) : ce que l'évènement lui
 * a rapporté en plus à la vente, ou fait économiser à l'achat. Sert au plafond par joueur et à ce que le joueur voit. Une
 * période a sa clé (évènement et début de la période) : la suivante repart de zéro. Sûr depuis tout fil ; ce qu'un joueur
 * prend sur son plafond se réserve d'un coup (deux ventes en même temps ne le dépassent pas).
 */
public final class Primes {

    /** Ligne du bilan d'une période : un joueur et son bonus. */
    public record Ligne(UUID joueur, double bonus) {
    }

    private final File fichier;
    private final Logger log;
    private final Map<String, Map<UUID, Double>> parPeriode = new ConcurrentHashMap<>();
    private volatile boolean modifie;

    public Primes(File dossier, Logger log) {
        this.fichier = new File(dossier, "primes.yml");
        this.log = log;
    }

    /** Bonus déjà touché par ce joueur pendant cette période. */
    public double bonus(String periode, UUID joueur) {
        Map<UUID, Double> m = periode == null ? null : parPeriode.get(periode);
        Double v = m == null ? null : m.get(joueur);
        return v == null ? 0 : v;
    }

    /** Ce qui reste à ce joueur sous le plafond (Double.MAX_VALUE sans plafond). */
    public double reste(String periode, UUID joueur, double plafond) {
        return plafond > 0 ? Math.max(0, plafond - bonus(periode, joueur)) : Double.MAX_VALUE;
    }

    /**
     * Réserve {@code voulu} de bonus pour ce joueur, au plus jusqu'au plafond (0 = sans plafond), et rend ce qui a été
     * accordé (arrondi au centime).
     */
    public double reserver(String periode, UUID joueur, double voulu, double plafond) {
        if (periode == null || joueur == null || !(voulu > 0) || !Double.isFinite(voulu)) {
            return 0;
        }
        double[] accorde = {0};
        parPeriode.computeIfAbsent(periode, k -> new ConcurrentHashMap<>()).compute(joueur, (k, avant) -> {
            double deja = avant == null ? 0 : avant;
            double possible = plafond > 0 ? Math.max(0, plafond - deja) : voulu;
            accorde[0] = arrondir(Math.min(voulu, possible));
            return deja + accorde[0];
        });
        if (accorde[0] > 0) {
            modifie = true;
        }
        return accorde[0];
    }

    /** Rend du bonus réservé (vente annulée, paiement refusé). */
    public void rendre(String periode, UUID joueur, double montant) {
        if (periode == null || joueur == null || !(montant > 0)) {
            return;
        }
        Map<UUID, Double> m = parPeriode.get(periode);
        if (m != null) {
            m.computeIfPresent(joueur, (k, avant) -> {
                double v = arrondir(avant - montant);
                return v > 0.004 ? v : null;
            });
            modifie = true;
        }
    }

    /** Joueurs de la période, du plus gros bonus au plus petit. */
    public List<Ligne> bilan(String periode) {
        Map<UUID, Double> m = periode == null ? null : parPeriode.get(periode);
        List<Ligne> out = new ArrayList<>();
        if (m != null) {
            m.forEach((j, v) -> out.add(new Ligne(j, v)));
        }
        out.sort(Comparator.comparingDouble(Ligne::bonus).reversed());
        return out;
    }

    /** Garde seulement les périodes en cours (celles des évènements actifs) : les autres sont finies. */
    public void garder(Collection<String> enCours) {
        Set<String> garder = Set.copyOf(enCours);
        if (parPeriode.keySet().removeIf(k -> !garder.contains(k))) {
            modifie = true;
        }
    }

    public void charger() {
        YamlConfiguration y = Stockage.lire(fichier, log);
        parPeriode.clear();
        if (y == null) {
            return;
        }
        ConfigurationSection s = y.getConfigurationSection("periodes");
        if (s == null) {
            return;
        }
        for (String periode : s.getKeys(false)) {
            ConfigurationSection p = s.getConfigurationSection(periode);
            if (p == null) {
                continue;
            }
            Map<UUID, Double> m = new ConcurrentHashMap<>();
            for (String id : p.getKeys(false)) {
                try {
                    double v = p.getDouble(id);
                    if (v > 0) {
                        m.put(UUID.fromString(id), v);
                    }
                } catch (IllegalArgumentException e) {
                    log.warning("donnees/primes.yml : joueur illisible « " + id + " », ignoré");
                }
            }
            parPeriode.put(periode, m);
        }
    }

    /** Écrit le fichier s'il a changé depuis la dernière écriture. */
    public synchronized boolean sauvegarder() {
        if (!modifie) {
            return true;
        }
        modifie = false;
        YamlConfiguration y = new YamlConfiguration();
        Map<String, Map<UUID, Double>> copie = new HashMap<>(parPeriode);
        copie.forEach((periode, m) -> m.forEach((j, v) -> y.set("periodes." + periode + "." + j, arrondir(v))));
        boolean ok = Stockage.ecrire(fichier, y, log);
        if (!ok) {
            modifie = true;
        }
        return ok;
    }

    private static double arrondir(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
