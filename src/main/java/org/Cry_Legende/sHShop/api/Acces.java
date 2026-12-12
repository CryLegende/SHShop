package org.Cry_Legende.sHShop.api;

/** Accès statique à l'API ({@link SHShopAPI#get()}), posé par SHShop au démarrage et retiré à l'arrêt. */
public final class Acces {

    static volatile SHShopAPI api;

    private Acces() {
    }

    /** Réservé à SHShop. */
    public static void definir(SHShopAPI nouvelle) {
        api = nouvelle;
    }
}
