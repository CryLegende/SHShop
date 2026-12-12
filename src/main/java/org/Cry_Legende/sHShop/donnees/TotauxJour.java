package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.sHShop.prix.Bareme;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ce que chaque joueur a vendu aujourd'hui, tous canaux : montant brut (pour le barème) et montant touché. Gardé en
 * mémoire, repris de la base au démarrage ; un nouveau jour (minuit au fuseau de config.yml) repart de zéro.
 * Chaque mise à jour d'un joueur est atomique : deux ventes simultanées ne se perdent jamais.
 */
public final class TotauxJour {

    private record Jour(long jour, double brut, double net) {
    }

    /** Ce que rapporte une vente : montant touché, et brut déjà vendu aujourd'hui avant elle. */
    public record Application(double net, double avant) {
    }

    private final Map<UUID, Jour> totaux = new ConcurrentHashMap<>();
    private volatile ZoneId fuseau;

    public TotauxJour(ZoneId fuseau) {
        this.fuseau = fuseau;
    }

    public void fuseau(ZoneId z) {
        this.fuseau = z;
    }

    public ZoneId fuseau() {
        return fuseau;
    }

    public long aujourdhui() {
        return LocalDate.now(fuseau).toEpochDay();
    }

    /** Ajoute une vente brute au total du jour du joueur et rend ce qu'elle rapporte d'après le barème. */
    public Application appliquer(UUID joueur, double brut, Bareme bareme) {
        long jour = aujourdhui();
        double[] sortie = new double[2];
        totaux.compute(joueur, (k, t) -> {
            double avant = t == null || t.jour() != jour ? 0 : t.brut();
            double dejaNet = t == null || t.jour() != jour ? 0 : t.net();
            double net = Math.max(0, Math.round(bareme.net(avant, brut) * 100.0) / 100.0);
            sortie[0] = net;
            sortie[1] = avant;
            return new Jour(jour, avant + brut, dejaNet + net);
        });
        return new Application(sortie[0], sortie[1]);
    }

    /** Une vente qui n'a pas pu être payée : retirée du total. */
    public void annuler(UUID joueur, double brut, double net) {
        long jour = aujourdhui();
        totaux.computeIfPresent(joueur, (k, t) -> t.jour() != jour ? t
                : new Jour(jour, Math.max(0, t.brut() - brut), Math.max(0, t.net() - net)));
    }

    /** Totaux du jour lus en base au démarrage ({brut, net}), ajoutés à ce qui est déjà compté. */
    public void reprendre(Map<UUID, double[]> base, long jour) {
        if (jour != aujourdhui()) {
            return;
        }
        base.forEach((joueur, v) -> totaux.merge(joueur, new Jour(jour, v[0], v[1]),
                (a, b) -> a.jour() != jour ? b : new Jour(jour, a.brut() + b.brut(), a.net() + b.net())));
    }

    public double brut(UUID joueur) {
        Jour t = totaux.get(joueur);
        return t == null || t.jour() != aujourdhui() ? 0 : t.brut();
    }

    public double net(UUID joueur) {
        Jour t = totaux.get(joueur);
        return t == null || t.jour() != aujourdhui() ? 0 : t.net();
    }

    /** Retire les joueurs dont le total date d'un autre jour. */
    public void nettoyer() {
        long jour = aujourdhui();
        totaux.values().removeIf(t -> t.jour() != jour);
    }
}
