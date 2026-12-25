package org.Cry_Legende.sHShop.batons;

import org.bukkit.Material;

import java.util.List;
import java.util.zip.CRC32;
import java.nio.charset.StandardCharsets;

/**
 * Un bâton de vente de batons.yml. {@code id} : la clé du fichier, en minuscules (c'est aussi la marque portée par les
 * objets donnés). {@code apparence} : empreinte du matériau, du nom, de la description, de l'éclat et du modèle ; un
 * bâton en circulation dont l'empreinte diffère est refait à l'identique du fichier (mêmes utilisations).
 */
public record Baton(String id, Material materiau, String nom, List<String> description, boolean brillant, String modele,
                    double multiplicateur, int utilisations) {

    public Baton {
        description = List.copyOf(description);
        modele = modele == null ? "" : modele;
    }

    /** Empreinte de l'apparence (stable d'un démarrage à l'autre). */
    public int apparence() {
        CRC32 c = new CRC32();
        StringBuilder b = new StringBuilder(materiau.name()).append('\n').append(nom).append('\n');
        for (String l : description) {
            b.append(l).append('\n');
        }
        b.append(brillant).append('\n').append(modele);
        c.update(b.toString().getBytes(StandardCharsets.UTF_8));
        return (int) c.getValue();
    }

    /** Une ligne de nom ou de description avec ses valeurs : {utilisations}, {maximum}, {multiplicateur}. */
    public String remplir(String texte, int restantes, int maximum, String multiplicateurTexte) {
        return texte.replace("{utilisations}", String.valueOf(restantes)).replace("{maximum}", String.valueOf(maximum))
                .replace("{multiplicateur}", multiplicateurTexte);
    }
}
