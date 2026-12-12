package org.Cry_Legende.sHShop.donnees;

import org.Cry_Legende.sHShop.Reglages;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.catalogue.Catalogue;
import org.Cry_Legende.sHShop.prix.EtatPrix;
import org.Cry_Legende.sHShop.prix.Marche;
import org.bukkit.Material;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Recalcul du cours du marché, sur le fil de la base : vendeurs différents par article et par jour (totaux par jour, plus
 * l'amorce reprise par matériau), moyenne récente contre moyenne de référence, puis un pas lissé vers la cible.
 * Aussi : la reprise unique de reprise/marche.csv.
 */
public final class CalculMarche {

    private final Logger log;
    private final Supplier<Reglages> reglages;
    private final Supplier<EtatPrix> etat;
    private final CoursMarche cours;
    private final Runnable apres;

    /** {@code apres} : appelé quand le cours a changé (reconstruction des prix). */
    public CalculMarche(Logger log, Supplier<Reglages> reglages, Supplier<EtatPrix> etat, CoursMarche cours, Runnable apres) {
        this.log = log;
        this.reglages = reglages;
        this.etat = etat;
        this.cours = cours;
        this.apres = apres;
    }

    public void recalculer(Base base) throws SQLException {
        Reglages r = reglages.get();
        if (!r.marcheActif) {
            return;
        }
        Catalogue c = etat.get().catalogue;
        Marche.Reglage mr = r.marche;
        LocalDate aujourdhui = LocalDate.now(r.fuseau);
        long auj = aujourdhui.toEpochDay();
        LocalDate depuis = aujourdhui.minusDays(mr.joursReference());
        Map<String, Map<Long, Integer>> vivants = base.vendeurs(depuis, aujourdhui, r.marcheSeuil);
        Map<String, Map<Long, Integer>> amorce = base.amorce(depuis, aujourdhui);
        Map<String, Double> anciens = cours.indices();
        Map<String, Double> nouveaux = new HashMap<>();
        Map<String, CoursMarche.Detail> details = new HashMap<>();
        for (Article a : c.articles()) {
            if (!a.vendable() || !EtatPrix.suitLeMarche(a, r.marcheExclusCategories, r.marcheExclusArticles)) {
                continue;
            }
            Map<Long, Integer> parJour = new HashMap<>(vivants.getOrDefault(a.cle, Map.of()));
            // l'amorce est par matériau : elle va à l'article de l'objet nu de ce matériau
            if (c.premierVendable(a.materiau) == a) {
                Map<Long, Integer> am = amorce.get(a.materiau.name());
                if (am != null) {
                    am.forEach((j, n) -> parJour.merge(j, n, Math::max));
                }
            }
            double recents = Marche.moyenne(parJour, auj, mr.joursRecents());
            double reference = Marche.moyenne(parJour, auj, mr.joursReference());
            double cible = Marche.cible(recents, reference, mr);
            nouveaux.put(a.cle, Marche.lisser(anciens.getOrDefault(a.cle, 1.0), cible, mr));
            details.put(a.cle, new CoursMarche.Detail(recents, reference, cible));
        }
        cours.publier(nouveaux, details, System.currentTimeMillis());
        cours.sauvegarder();
        apres.run();
    }

    /**
     * Reprise unique de reprise/marche.csv (« jour;materiau;joueurs_distincts;quantite;montant », une ligne d'en-tête
     * permise) quand l'amorce est vide ; le fichier est ensuite renommé. Vrai si quelque chose a été repris.
     */
    public boolean reprendre(Base base, File csv) throws SQLException {
        if (!csv.isFile()) {
            return false;
        }
        if (!base.amorceVide()) {
            log.warning(csv.getPath() + " ignoré : le marché a déjà une reprise en base");
            return false;
        }
        List<String> lignes;
        try {
            lignes = Files.readAllLines(csv.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.severe(csv.getPath() + " illisible : " + e.getMessage());
            return false;
        }
        List<Base.Amorce> lues = new ArrayList<>();
        int ignorees = 0;
        for (String brute : lignes) {
            String l = brute.strip();
            if (l.isEmpty() || l.startsWith("#")) {
                continue;
            }
            String[] t = l.split(";", -1);
            try {
                LocalDate jour = LocalDate.parse(t[0].strip());
                Material m = Material.matchMaterial(t[1].strip());
                if (m == null) {
                    ignorees++;
                    continue;
                }
                lues.add(new Base.Amorce(jour, m.name(), Integer.parseInt(t[2].strip()), Long.parseLong(t[3].strip()),
                        Double.parseDouble(t[4].strip().replace(',', '.'))));
            } catch (DateTimeParseException | ArrayIndexOutOfBoundsException | NumberFormatException e) {
                if (!lues.isEmpty() || !l.toLowerCase(Locale.ROOT).startsWith("jour")) {
                    ignorees++;
                }
            }
        }
        if (lues.isEmpty()) {
            log.warning(csv.getPath() + " : aucune ligne lisible, rien repris");
            return false;
        }
        base.importerAmorce(lues);
        Stockage.marquerImporte(csv, log);
        log.info("Marché : " + lues.size() + " ligne(s) reprise(s) de " + csv.getName() + (ignorees > 0 ? ", " + ignorees + " ignorée(s)" : "") + ".");
        return true;
    }
}
