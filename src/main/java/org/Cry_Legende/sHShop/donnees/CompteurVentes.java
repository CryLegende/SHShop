package org.Cry_Legende.sHShop.donnees;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/**
 * Nombre de ventes de chaque joueur (%shshop_ventes%) : une vente = une opération de la boutique payée (un clic de menu,
 * un /vendre, une fermeture du menu de dépôt, tout un /vendre pages), quel que soit le nombre d'objets différents vendus.
 * Aussi le montant touché par chaque joueur en vendant (%shshop_ventes_montant%), sur les canaux de compteur-montant.canaux.
 * Gardés dans donnees/ventes.yml (« joueurs: <uuid>: <n> » et « montants: <uuid>: <SHCoins> »). Gardé dans donnees/ventes.yml (« joueurs: <uuid>: <n> »).
 */
public final class CompteurVentes {

    private final File fichier;
    private final Logger log;
    private final Map<UUID, Integer> ventes = new ConcurrentHashMap<>();
    private final Map<UUID, Double> montants = new ConcurrentHashMap<>();
    private final AtomicBoolean modifie = new AtomicBoolean();

    public CompteurVentes(File dossier, Logger log) {
        this.fichier = new File(dossier, "ventes.yml");
        this.log = log;
    }

    public int ventes(UUID joueur) {
        return ventes.getOrDefault(joueur, 0);
    }

    public void ajouter(UUID joueur, int n) {
        if (n > 0) {
            ventes.merge(joueur, n, Integer::sum);
            modifie.set(true);
        }
    }

    /** Montant touché par le joueur en vendant, depuis le début (jamais négatif). */
    public double montant(UUID joueur) {
        return montants.getOrDefault(joueur, 0.0);
    }

    /** Ajoute (ou retire, vente annulée) un montant touché ; le total ne descend jamais sous zéro. */
    public void ajouterMontant(UUID joueur, double montant) {
        if (montant != 0 && Double.isFinite(montant)) {
            montants.compute(joueur, (id, avant) -> {
                double total = (avant == null ? 0 : avant) + montant;
                return total > 0 ? total : null;
            });
            modifie.set(true);
        }
    }

    public void charger() {
        ventes.clear();
        montants.clear();
        YamlConfiguration y = Stockage.lire(fichier, log);
        lireDans(y, ventes);
        ConfigurationSection s = y == null ? null : y.getConfigurationSection("montants");
        if (s != null) {
            for (String cle : s.getKeys(false)) {
                try {
                    double m = s.getDouble(cle);
                    if (m > 0 && Double.isFinite(m)) {
                        montants.put(UUID.fromString(cle), m);
                    }
                } catch (IllegalArgumentException ignored) {
                    // ligne abîmée : ignorée
                }
            }
        }
    }

    /** Reprise unique : un fichier au même format, pris seulement si le compteur est vide ; renvoie le nombre de joueurs repris. */
    public int reprendre(File reprise) {
        if (!reprise.isFile()) {
            return -1;
        }
        if (!ventes.isEmpty()) {
            log.warning(reprise.getPath() + " ignoré : le compteur de ventes n'est pas vide");
            return -1;
        }
        Map<UUID, Integer> lus = new HashMap<>();
        lireDans(Stockage.lire(reprise, log), lus);
        ventes.putAll(lus);
        modifie.set(true);
        if (sauvegarder()) {
            Stockage.marquerImporte(reprise, log);
        }
        return lus.size();
    }

    private static void lireDans(YamlConfiguration y, Map<UUID, Integer> dans) {
        ConfigurationSection s = y == null ? null : y.getConfigurationSection("joueurs");
        if (s == null) {
            return;
        }
        for (String cle : s.getKeys(false)) {
            try {
                dans.put(UUID.fromString(cle), s.getInt(cle));
            } catch (IllegalArgumentException ignored) {
                // ligne abîmée : ignorée
            }
        }
    }

    /** Écrit le fichier s'il a changé (hors du fil du serveur ou à l'arrêt). */
    public synchronized boolean sauvegarder() {
        if (!modifie.getAndSet(false)) {
            return true;
        }
        YamlConfiguration y = new YamlConfiguration();
        new HashMap<>(ventes).forEach((id, n) -> y.set("joueurs." + id, n));
        new HashMap<>(montants).forEach((id, m) -> y.set("montants." + id, Math.round(m * 100) / 100.0));
        if (!Stockage.ecrire(fichier, y, log)) {
            modifie.set(true);
            return false;
        }
        return true;
    }
}
