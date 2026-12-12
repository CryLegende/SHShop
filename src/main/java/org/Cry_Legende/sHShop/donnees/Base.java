package org.Cry_Legende.sHShop.donnees;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Les tables MariaDB de la boutique, utilisées seulement par le fil de la base ({@link Journal}) :
 * <ul>
 *     <li>{@code jours} : par jour, joueur, article et canal, ce qui a été vendu (quantité, montant touché, montant brut)
 *     et acheté ;</li>
 *     <li>{@code transactions} : le détail de chaque transaction faite dans la boutique ;</li>
 *     <li>{@code amorce} : les vendeurs par jour et par matériau d'avant la boutique, repris une fois pour le marché.</li>
 * </ul>
 * Toutes les tables ont la même collation, posée à la création (la base peut avoir une autre collation par défaut).
 */
public final class Base {

    private static final Pattern PREFIXE = Pattern.compile("[A-Za-z0-9_]{0,32}");
    private static final String TABLE = " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci";

    /** Une transaction lue dans le journal. */
    public record Ligne(long quand, String nom, String type, String canal, String article, String materiau, int quantite, double montant) {
    }

    /** Totaux d'un canal : quantités, montants et joueurs différents. */
    public record TotalCanal(String canal, long venteQuantite, double venteMontant, long achatQuantite, double achatMontant, int joueurs) {
    }

    /** Un article vendu sur la période. */
    public record TotalArticle(String article, long quantite, double montant) {
    }

    /** Une ligne de reprise du marché. */
    public record Amorce(LocalDate jour, String materiau, int joueurs, long quantite, double montant) {
    }

    private final HikariDataSource source;
    private final String jours;
    private final String transactions;
    private final String amorce;

    public Base(ConfigurationSection c) {
        String prefixe = c.getString("prefixe", "shshop_");
        if (!PREFIXE.matcher(prefixe).matches()) {
            throw new IllegalArgumentException("base-de-donnees.prefixe : lettres, chiffres et _ seulement (" + prefixe + ")");
        }
        this.jours = "`" + prefixe + "jours`";
        this.transactions = "`" + prefixe + "transactions`";
        this.amorce = "`" + prefixe + "amorce`";
        HikariConfig h = new HikariConfig();
        h.setDriverClassName("org.mariadb.jdbc.Driver");
        h.setJdbcUrl("jdbc:mariadb://" + c.getString("hote", "localhost") + ":" + c.getInt("port", 3306) + "/"
                + c.getString("base", "Opale") + "?useBulkStmts=true&rewriteBatchedStatements=true");
        h.setUsername(c.getString("utilisateur", "Serveur"));
        h.setPassword(c.getString("mot-de-passe", ""));
        h.setMaximumPoolSize(Math.max(1, c.getInt("connexions", 2)));
        h.setMinimumIdle(1);
        h.setConnectionTimeout(5000);
        h.setInitializationFailTimeout(5000);
        h.setPoolName("SHShop");
        this.source = new HikariDataSource(h);
    }

    public void creerTables() throws SQLException {
        try (Connection co = source.getConnection(); Statement s = co.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + jours + " ("
                    + "jour DATE NOT NULL,"
                    + "uuid CHAR(36) NOT NULL,"
                    + "article VARCHAR(96) NOT NULL,"
                    + "canal VARCHAR(16) NOT NULL,"
                    + "vente_quantite BIGINT NOT NULL DEFAULT 0,"
                    + "vente_montant DECIMAL(20,2) NOT NULL DEFAULT 0,"
                    + "vente_brut DECIMAL(20,2) NOT NULL DEFAULT 0,"
                    + "achat_quantite BIGINT NOT NULL DEFAULT 0,"
                    + "achat_montant DECIMAL(20,2) NOT NULL DEFAULT 0,"
                    + "PRIMARY KEY (jour, uuid, article, canal),"
                    + "KEY jour_article (jour, article),"
                    + "KEY uuid_jour (uuid, jour))" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + transactions + " ("
                    + "id BIGINT AUTO_INCREMENT PRIMARY KEY,"
                    + "quand BIGINT NOT NULL,"
                    + "uuid CHAR(36) NOT NULL,"
                    + "nom VARCHAR(16) NOT NULL,"
                    + "type VARCHAR(8) NOT NULL,"
                    + "canal VARCHAR(16) NOT NULL,"
                    + "article VARCHAR(96) NOT NULL,"
                    + "materiau VARCHAR(64) NOT NULL,"
                    + "quantite INT NOT NULL,"
                    + "montant DECIMAL(20,2) NOT NULL,"
                    + "KEY uuid_quand (uuid, quand),"
                    + "KEY quand (quand))" + TABLE);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS " + amorce + " ("
                    + "jour DATE NOT NULL,"
                    + "materiau VARCHAR(64) NOT NULL,"
                    + "joueurs INT NOT NULL,"
                    + "quantite BIGINT NOT NULL,"
                    + "montant DECIMAL(20,2) NOT NULL,"
                    + "PRIMARY KEY (jour, materiau))" + TABLE);
        }
    }

    private static BigDecimal deci(double v) {
        return BigDecimal.valueOf(Double.isFinite(v) ? v : 0).setScale(2, RoundingMode.HALF_UP);
    }

    private static String borne(String s, int max) {
        String t = s == null ? "" : s;
        return t.length() > max ? t.substring(0, max) : t;
    }

    /** La base répond (pour distinguer une ligne refusée d'une base injoignable). */
    public boolean joignable() {
        try (Connection co = source.getConnection()) {
            return co.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    /** Ajoute des totaux par jour et écrit des transactions, en une seule transaction SQL. */
    public void ecrire(Map<Journal.CleJour, double[]> ajouts, List<Journal.Mouvement> lignes) throws SQLException {
        try (Connection co = source.getConnection()) {
            co.setAutoCommit(false);
            try {
                if (!ajouts.isEmpty()) {
                    try (PreparedStatement ps = co.prepareStatement("INSERT INTO " + jours
                            + " (jour, uuid, article, canal, vente_quantite, vente_montant, vente_brut, achat_quantite, achat_montant)"
                            + " VALUES (?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE"
                            + " vente_quantite = vente_quantite + VALUES(vente_quantite), vente_montant = vente_montant + VALUES(vente_montant),"
                            + " vente_brut = vente_brut + VALUES(vente_brut), achat_quantite = achat_quantite + VALUES(achat_quantite),"
                            + " achat_montant = achat_montant + VALUES(achat_montant)")) {
                        for (Map.Entry<Journal.CleJour, double[]> e : ajouts.entrySet()) {
                            Journal.CleJour k = e.getKey();
                            double[] v = e.getValue();
                            ps.setDate(1, Date.valueOf(LocalDate.ofEpochDay(k.jour())));
                            ps.setString(2, k.uuid().toString());
                            ps.setString(3, borne(k.article(), 96));
                            ps.setString(4, borne(k.canal(), 16));
                            ps.setLong(5, (long) v[0]);
                            ps.setBigDecimal(6, deci(v[1]));
                            ps.setBigDecimal(7, deci(v[2]));
                            ps.setLong(8, (long) v[3]);
                            ps.setBigDecimal(9, deci(v[4]));
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                if (!lignes.isEmpty()) {
                    try (PreparedStatement ps = co.prepareStatement("INSERT INTO " + transactions
                            + " (quand, uuid, nom, type, canal, article, materiau, quantite, montant) VALUES (?,?,?,?,?,?,?,?,?)")) {
                        for (Journal.Mouvement m : lignes) {
                            ps.setLong(1, m.quand());
                            ps.setString(2, m.uuid().toString());
                            ps.setString(3, borne(m.nom(), 16));
                            ps.setString(4, m.type().code);
                            ps.setString(5, borne(m.canal(), 16));
                            ps.setString(6, borne(m.article(), 96));
                            ps.setString(7, borne(m.materiau(), 64));
                            ps.setInt(8, m.quantite());
                            ps.setBigDecimal(9, deci(m.montant()));
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                co.commit();
            } catch (SQLException | RuntimeException e) {
                // rien ne doit rester à moitié écrit : le finally remettrait l'auto-validation sur une transaction ouverte
                try {
                    co.rollback();
                } catch (SQLException ignored) {
                    // connexion perdue : la base a déjà tout annulé
                }
                throw e;
            } finally {
                co.setAutoCommit(true);
            }
        }
    }

    /** Ce que chaque joueur a vendu ce jour-là, tous canaux : uuid → {brut, touché}. */
    public Map<UUID, double[]> totauxDuJour(LocalDate jour) throws SQLException {
        Map<UUID, double[]> out = new HashMap<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT uuid, SUM(vente_brut), SUM(vente_montant) FROM " + jours
                     + " WHERE jour = ? GROUP BY uuid")) {
            ps.setDate(1, Date.valueOf(jour));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.put(UUID.fromString(rs.getString(1)), new double[]{rs.getBigDecimal(2).doubleValue(), rs.getBigDecimal(3).doubleValue()});
                    } catch (IllegalArgumentException ignored) {
                        // uuid abîmé : ignoré
                    }
                }
            }
        }
        return out;
    }

    /**
     * Vendeurs différents par article et par jour sur [depuis ; avant[ : un joueur compte s'il a vendu au moins {@code seuil}
     * unités de l'article ce jour-là (tous canaux). article → (epochDay → vendeurs).
     */
    public Map<String, Map<Long, Integer>> vendeurs(LocalDate depuis, LocalDate avant, int seuil) throws SQLException {
        Map<String, Map<Long, Integer>> out = new HashMap<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT jour, article, COUNT(*) FROM (SELECT jour, article, uuid, SUM(vente_quantite) q FROM "
                     + jours + " WHERE jour >= ? AND jour < ? GROUP BY jour, article, uuid HAVING q >= ?) t GROUP BY jour, article")) {
            ps.setDate(1, Date.valueOf(depuis));
            ps.setDate(2, Date.valueOf(avant));
            ps.setLong(3, seuil);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.computeIfAbsent(rs.getString(2), k -> new HashMap<>()).put(rs.getDate(1).toLocalDate().toEpochDay(), rs.getInt(3));
                }
            }
        }
        return out;
    }

    /** Vendeurs repris (amorce) par matériau et par jour sur [depuis ; avant[ : matériau → (epochDay → vendeurs). */
    public Map<String, Map<Long, Integer>> amorce(LocalDate depuis, LocalDate avant) throws SQLException {
        Map<String, Map<Long, Integer>> out = new HashMap<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT jour, materiau, joueurs FROM " + amorce + " WHERE jour >= ? AND jour < ?")) {
            ps.setDate(1, Date.valueOf(depuis));
            ps.setDate(2, Date.valueOf(avant));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.computeIfAbsent(rs.getString(2), k -> new HashMap<>()).put(rs.getDate(1).toLocalDate().toEpochDay(), rs.getInt(3));
                }
            }
        }
        return out;
    }

    public boolean amorceVide() throws SQLException {
        try (Connection co = source.getConnection(); Statement s = co.createStatement();
             ResultSet rs = s.executeQuery("SELECT 1 FROM " + amorce + " LIMIT 1")) {
            return !rs.next();
        }
    }

    public void importerAmorce(List<Amorce> lignes) throws SQLException {
        try (Connection co = source.getConnection()) {
            co.setAutoCommit(false);
            try (PreparedStatement ps = co.prepareStatement("INSERT INTO " + amorce + " (jour, materiau, joueurs, quantite, montant)"
                    + " VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE joueurs = VALUES(joueurs), quantite = VALUES(quantite), montant = VALUES(montant)")) {
                for (Amorce a : lignes) {
                    ps.setDate(1, Date.valueOf(a.jour()));
                    ps.setString(2, a.materiau());
                    ps.setInt(3, a.joueurs());
                    ps.setLong(4, a.quantite());
                    ps.setBigDecimal(5, deci(a.montant()));
                    ps.addBatch();
                }
                ps.executeBatch();
                co.commit();
            } catch (SQLException | RuntimeException e) {
                // rien ne doit rester à moitié écrit : le finally remettrait l'auto-validation sur une transaction ouverte
                try {
                    co.rollback();
                } catch (SQLException ignored) {
                    // connexion perdue : la base a déjà tout annulé
                }
                throw e;
            } finally {
                co.setAutoCommit(true);
            }
        }
    }

    /** Les transactions d'un joueur depuis cet instant, plus récentes d'abord. */
    public List<Ligne> journal(UUID joueur, long depuis, int limite) throws SQLException {
        List<Ligne> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT quand, nom, type, canal, article, materiau, quantite, montant FROM " + transactions
                     + " WHERE uuid = ? AND quand >= ? ORDER BY quand DESC, id DESC LIMIT ?")) {
            ps.setString(1, joueur.toString());
            ps.setLong(2, depuis);
            ps.setInt(3, limite);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new Ligne(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                            rs.getInt(7), rs.getBigDecimal(8).doubleValue()));
                }
            }
        }
        return out;
    }

    /** Totaux par canal depuis ce jour (compris). */
    public List<TotalCanal> canaux(LocalDate depuis) throws SQLException {
        List<TotalCanal> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT canal, SUM(vente_quantite), SUM(vente_montant), SUM(achat_quantite), SUM(achat_montant),"
                     + " COUNT(DISTINCT uuid) FROM " + jours + " WHERE jour >= ? GROUP BY canal ORDER BY SUM(vente_montant) DESC")) {
            ps.setDate(1, Date.valueOf(depuis));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TotalCanal(rs.getString(1), rs.getLong(2), rs.getBigDecimal(3).doubleValue(), rs.getLong(4),
                            rs.getBigDecimal(5).doubleValue(), rs.getInt(6)));
                }
            }
        }
        return out;
    }

    /** Articles les plus vendus (montant) depuis ce jour. */
    public List<TotalArticle> articles(LocalDate depuis, int limite) throws SQLException {
        List<TotalArticle> out = new ArrayList<>();
        try (Connection co = source.getConnection();
             PreparedStatement ps = co.prepareStatement("SELECT article, SUM(vente_quantite), SUM(vente_montant) FROM " + jours
                     + " WHERE jour >= ? GROUP BY article HAVING SUM(vente_quantite) > 0 ORDER BY SUM(vente_montant) DESC LIMIT ?")) {
            ps.setDate(1, Date.valueOf(depuis));
            ps.setInt(2, limite);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TotalArticle(rs.getString(1), rs.getLong(2), rs.getBigDecimal(3).doubleValue()));
                }
            }
        }
        return out;
    }

    /** Efface les totaux et le journal trop anciens, par paquets ; nombre de lignes effacées. */
    public int purger(LocalDate joursAvant, long transactionsAvant) throws SQLException {
        int n = 0;
        try (Connection co = source.getConnection()) {
            Map<String, Object> requetes = new LinkedHashMap<>();
            requetes.put("DELETE FROM " + jours + " WHERE jour < ? LIMIT 5000", Date.valueOf(joursAvant));
            requetes.put("DELETE FROM " + transactions + " WHERE quand < ? LIMIT 5000", transactionsAvant);
            requetes.put("DELETE FROM " + amorce + " WHERE jour < ? LIMIT 5000", Date.valueOf(joursAvant));
            for (Map.Entry<String, Object> r : requetes.entrySet()) {
                try (PreparedStatement ps = co.prepareStatement(r.getKey())) {
                    ps.setObject(1, r.getValue());
                    int k;
                    do {
                        k = ps.executeUpdate();
                        n += k;
                    } while (k == 5000);
                }
            }
        }
        return n;
    }

    public void fermer() {
        source.close();
    }
}
