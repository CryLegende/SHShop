package org.Cry_Legende.sHShop.donnees;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Les ventes d'un même objet gardées pour le rachat, en lots datés : chaque lot garde sa quantité, ce qu'il a rapporté,
 * l'heure de sa vente et son heure d'expiration, qui ne bouge jamais. Une vente faite peu après la précédente rejoint son
 * lot (et donc son expiration, plus proche) ; un lot expiré n'est plus rachetable. Le rachat prend les plus anciens lots
 * d'abord. Pas de verrou ici : l'appelant tient celui de la liste du joueur.
 */
public final class LotsRachat {

    /** Un lot : quantité, ce qu'il a rapporté, heure de vente et d'expiration (ms). */
    public static final class Lot {
        public long quantite;
        public double prix;
        public final long vendu;
        public final long expire;

        public Lot(long quantite, double prix, long vendu, long expire) {
            this.quantite = quantite;
            this.prix = prix;
            this.vendu = vendu;
            this.expire = expire;
        }
    }

    private final List<Lot> lots = new ArrayList<>(2);

    /** Ajoute une vente ; elle rejoint le dernier lot s'il a été vendu il y a moins de {@code fusionMs} (sans repousser son expiration). */
    public void ajouter(long quantite, double prix, long maintenant, long dureeMs, long fusionMs) {
        if (quantite <= 0) {
            return;
        }
        Lot dernier = lots.isEmpty() ? null : lots.getLast();
        if (dernier != null && maintenant - dernier.vendu < fusionMs && dernier.expire > maintenant) {
            dernier.quantite += quantite;
            dernier.prix += prix;
            return;
        }
        lots.add(new Lot(quantite, prix, maintenant, maintenant + dureeMs));
    }

    /** Retire les lots expirés ; vrai si quelque chose a été retiré. */
    public boolean purger(long maintenant) {
        return lots.removeIf(l -> l.expire <= maintenant || l.quantite <= 0);
    }

    /** Quantité encore rachetable. */
    public long quantite(long maintenant) {
        long n = 0;
        for (Lot l : lots) {
            if (l.expire > maintenant) {
                n += l.quantite;
            }
        }
        return n;
    }

    /** Ce qu'a rapporté la quantité encore rachetable. */
    public double prix(long maintenant) {
        double p = 0;
        for (Lot l : lots) {
            if (l.expire > maintenant) {
                p += l.prix;
            }
        }
        return p;
    }

    /** Expiration du dernier lot encore rachetable (quand l'entrée disparaît), 0 s'il n'y en a plus. */
    public long expire(long maintenant) {
        long e = 0;
        for (Lot l : lots) {
            if (l.expire > maintenant) {
                e = Math.max(e, l.expire);
            }
        }
        return e;
    }

    /** Heure de la vente la plus récente encore rachetable, 0 sinon. */
    public long vendu(long maintenant) {
        long v = 0;
        for (Lot l : lots) {
            if (l.expire > maintenant) {
                v = Math.max(v, l.vendu);
            }
        }
        return v;
    }

    /** Ce qu'ont rapporté les {@code n} plus anciens objets encore rachetables (sans rien retirer). */
    public double recuPour(long n, long maintenant) {
        double p = 0;
        long reste = n;
        for (Lot l : lots) {
            if (reste <= 0) {
                break;
            }
            if (l.expire <= maintenant || l.quantite <= 0) {
                continue;
            }
            long k = Math.min(reste, l.quantite);
            p += part(l, k);
            reste -= k;
        }
        return Math.round(p * 100.0) / 100.0;
    }

    /** Part du prix d'un lot pour {@code k} objets, au centime ; tout le lot coûte exactement ce qu'il reste. */
    static double part(Lot l, long k) {
        if (k >= l.quantite) {
            return l.prix;
        }
        return Math.round(l.prix * k / l.quantite * 100.0) / 100.0;
    }

    /** Retire jusqu'à {@code n} objets encore rachetables, des plus anciens lots aux plus récents ; rend les morceaux pris. */
    public List<Lot> prendre(long n, long maintenant) {
        List<Lot> pris = new ArrayList<>(1);
        long reste = n;
        for (Lot l : lots) {
            if (reste <= 0) {
                break;
            }
            if (l.expire <= maintenant || l.quantite <= 0) {
                continue;
            }
            long k = Math.min(reste, l.quantite);
            double p = part(l, k);
            l.quantite -= k;
            l.prix = Math.max(0, l.prix - p);
            pris.add(new Lot(k, p, l.vendu, l.expire));
            reste -= k;
        }
        lots.removeIf(l -> l.quantite <= 0);
        return pris;
    }

    /** Remet des morceaux pris (rachat qui n'a pas pu se faire), avec leurs heures d'origine. */
    public void remettre(List<Lot> morceaux) {
        for (Lot m : morceaux) {
            Lot meme = null;
            for (Lot l : lots) {
                if (l.vendu == m.vendu && l.expire == m.expire) {
                    meme = l;
                    break;
                }
            }
            if (meme != null) {
                meme.quantite += m.quantite;
                meme.prix += m.prix;
            } else {
                lots.add(new Lot(m.quantite, m.prix, m.vendu, m.expire));
            }
        }
        lots.sort(Comparator.comparingLong(l -> l.vendu));
    }

    /** Les lots, du plus ancien au plus récent (lecture et sauvegarde). */
    public List<Lot> lots() {
        return lots;
    }

    public boolean vide() {
        return lots.isEmpty();
    }
}
