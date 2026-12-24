package org.Cry_Legende.sHShop.donnees;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ventes déclarées par un autre plugin (coffres, bâtons) dans les dix dernières minutes : annuler l'une d'elles défait
 * exactement ce que sa déclaration a fait, le brut compté et le bonus pris sur le plafond. Sûr depuis tout fil. Noter une
 * vente ne regarde jamais les autres : les vieilles partent par la tâche régulière ({@link #oublier}).
 */
public final class Declarees {

    /** Brut compté après bonus, bonus pris sur le plafond, période de l'évènement et heure de la vente (ms). */
    public record Vente(double brut, double prime, String periode, long quand) {
    }

    private static final long GARDE = 600_000L;

    private final Map<String, Deque<Vente>> ventes = new ConcurrentHashMap<>();

    /** Note une vente ; deux ventes identiques (même clé) sont gardées toutes les deux. */
    public void noter(String cle, Vente v) {
        ventes.compute(cle, (k, deja) -> {
            Deque<Vente> l = deja != null ? deja : new ArrayDeque<>(1);
            l.addLast(v);
            return l;
        });
    }

    /** Retire et rend la dernière vente notée sous cette clé, ou null si elle est inconnue ou trop ancienne. */
    public Vente reprendre(String cle, long maintenant) {
        Vente[] prise = {null};
        ventes.computeIfPresent(cle, (k, l) -> {
            prise[0] = l.pollLast();
            return l.isEmpty() ? null : l;
        });
        return prise[0] == null || maintenant - prise[0].quand() > GARDE ? null : prise[0];
    }

    /** Oublie les ventes trop anciennes pour être annulées (tâche régulière, hors des fils du jeu). */
    public void oublier(long maintenant) {
        for (String cle : ventes.keySet()) {
            ventes.computeIfPresent(cle, (k, l) -> {
                l.removeIf(v -> maintenant - v.quand() > GARDE);
                return l.isEmpty() ? null : l;
            });
        }
    }

    int nombre() {
        return ventes.size();
    }
}
