package stocktrack.db;

import org.postgresql.util.PSQLException;
import stocktrack.model.Entities.*;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class StockDao {
    private final DbConnector connector;

    public StockDao(DbConnector connector) { this.connector = connector; }

    @FunctionalInterface interface RowReader<T> { T read(ResultSet result) throws SQLException; }

    private <T> List<T> runQuery(String sql, RowReader<T> reader, Object... params) throws SQLException {
        try (Connection conn = connector.connect(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            fillParams(stmt, params);
            try (ResultSet result = stmt.executeQuery()) {
                List<T> items = new ArrayList<>();
                while (result.next()) items.add(reader.read(result));
                return items;
            }
        }
    }

    private int runUpdate(String sql, Object... params) throws SQLException {
        try (Connection conn = connector.connect(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            fillParams(stmt, params);
            return stmt.executeUpdate();
        }
    }

    private static void fillParams(PreparedStatement stmt, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object param = params[i];
            if (param instanceof LocalDate day) stmt.setDate(i + 1, Date.valueOf(day));
            else stmt.setObject(i + 1, param);
        }
    }

    private static LocalDate readDate(ResultSet result, String column) throws SQLException {
        Date sqlDate = result.getDate(column);
        return sqlDate == null ? null : sqlDate.toLocalDate();
    }

    private static Double readNullableDouble(ResultSet result, String column) throws SQLException {
        double num = result.getDouble(column);
        return result.wasNull() ? null : num;
    }

    private static final java.util.Map<String, String> RULE_MESSAGES = java.util.Map.of(
        "users_role_check",                  "A user's role must be investor or admin.",
        "pricehistory_check",                "Open, high, low and close prices must all be greater than 0.",
        "pricehistory_check1",               "The open price must be between the low and high prices (low <= open <= high).",
        "pricehistory_check2",               "The close price must be between the low and high prices (low <= close <= high).",
        "pricehistory_volume_check",         "Volume can't be negative.",
        "trade_price_per_share_check",       "The price per share must be greater than 0.",
        "trade_shares_check",                "The number of shares must be greater than 0.",
        "trade_trade_type_check",            "A trade must be either a buy or a sell.",
        "sectortarget_target_percent_check", "A sector target must be between 0% and 100%.");

    public static String friendly(Exception e) {
        if (e instanceof PSQLException pgErr && pgErr.getServerErrorMessage() != null) {
            String message = pgErr.getServerErrorMessage().getMessage();
            String sqlState = pgErr.getSQLState();
            String constraint = pgErr.getServerErrorMessage().getConstraint();
            String detail = pgErr.getServerErrorMessage().getDetail() == null ? "" : pgErr.getServerErrorMessage().getDetail();

            if ("23505".equals(sqlState) && constraint != null && constraint.endsWith("user_id_name_key"))
                return "You already have one with that name. Pick a different name.";
            if ("23505".equals(sqlState) && "users_username_key".equals(constraint))
                return "That username is already taken. Pick a different one.";
            if ("23505".equals(sqlState) && "users_email_key".equals(constraint))
                return "An account with that email address already exists.";
            if ("23505".equals(sqlState))
                return "That value already exists: " + detail;

            if ("23514".equals(sqlState)) {
                String rule = constraint == null ? null : RULE_MESSAGES.get(constraint);
                return rule != null ? rule : "That value isn't allowed by the database rules (" + constraint + ").";
            }

            if ("23503".equals(sqlState)) {
                if (message.startsWith("update or delete")) {
                    return "This record is still used by other data, so it can't be changed or deleted. " + detail;
                }
                return "That refers to something that doesn't exist. " + detail;
            }

            if ("23502".equals(sqlState))
                return "A required field is missing: " + pgErr.getServerErrorMessage().getColumn() + ".";

            if ("22001".equals(sqlState))
                return "One of the values is too long. " + message;

            return message;
        }

        if (e instanceof SQLException sqlErr && sqlErr.getSQLState() != null && sqlErr.getSQLState().startsWith("08"))
            return "Can't connect to the database. Make sure PostgreSQL is running, then try again.";

        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    private static final String LAST_TWO_PRICES = """
        (SELECT ticker,
                MAX(close_price) FILTER (WHERE rn = 1) AS last_close,
                MAX(close_price) FILTER (WHERE rn = 2) AS prev_close,
                MAX(price_date)  FILTER (WHERE rn = 1) AS last_date
         FROM (SELECT ticker, price_date, close_price,
                      row_number() OVER (PARTITION BY ticker ORDER BY price_date DESC) AS rn
               FROM PriceHistory) x
         WHERE rn <= 2
         GROUP BY ticker)
        """;

    private static final String NET_HOLDINGS = """
        (SELECT portfolio_id, ticker,
                SUM(CASE WHEN trade_type = 'buy' THEN shares ELSE -shares END) AS net_shares,
                SUM(CASE WHEN trade_type = 'buy' THEN shares * price_per_share ELSE 0 END)
                  / NULLIF(SUM(CASE WHEN trade_type = 'buy' THEN shares ELSE 0 END), 0) AS avg_cost
         FROM Trade
         GROUP BY portfolio_id, ticker)
        """;

    private static String nextIdSql(String table, String column) {
        return "(SELECT COALESCE(MAX(" + column + "), 0) + 1 FROM " + table + ")";
    }

    private static User toUser(ResultSet result) throws SQLException {
        return new User(result.getInt("user_id"), result.getString("username"), result.getString("email"),
                result.getString("role"), readDate(result, "join_date"));
    }

    public List<User> users() throws SQLException {
        return runQuery("SELECT * FROM Users ORDER BY role DESC, username", StockDao::toUser);
    }

    public User createUser(String username, String email) throws SQLException {
        return runQuery("INSERT INTO Users (user_id, username, email, role, join_date) VALUES ("
                        + nextIdSql("Users", "user_id") + ", ?, ?, 'investor', CURRENT_DATE) RETURNING *",
                StockDao::toUser, username.trim(), email.trim()).get(0);
    }

    public void setUserRole(int userId, String role) throws SQLException {
        runUpdate("UPDATE Users SET role = ? WHERE user_id = ?", role, userId);
    }

    public List<Sector> sectors() throws SQLException {
        return runQuery("""
            SELECT s.sector_id, s.sector_name, COUNT(c.ticker) AS n
            FROM sector s LEFT JOIN company c ON c.sector_id = s.sector_id
            GROUP BY s.sector_id, s.sector_name ORDER BY s.sector_name
            """, result -> new Sector(result.getInt("sector_id"), result.getString("sector_name"), result.getInt("n")));
    }

    public void addSector(String name) throws SQLException {
        runUpdate("INSERT INTO Sector (sector_id, sector_name) VALUES (" + nextIdSql("Sector", "sector_id") + ", ?)",
                name.trim());
    }

    public void renameSector(int sectorId, String name) throws SQLException {
        runUpdate("UPDATE sector SET sector_name = ? WHERE sector_id = ?", name.trim(), sectorId);
    }

    public void deleteSector(int sectorId) throws SQLException {
        runUpdate("DELETE FROM sector WHERE sector_id = ?", sectorId);
    }

    private static Company toCompany(ResultSet result) throws SQLException {
        return new Company(result.getString("ticker"), result.getString("company_name"), result.getString("exchange"),
                result.getInt("sector_id"), result.getString("sector_name"), result.getDouble("last_close"),
                result.getDouble("prev_close"), readDate(result, "last_date"));
    }

    private static final String COMPANY_SQL = """
        SELECT c.ticker, c.company_name, c.exchange, c.sector_id, s.sector_name,
               lp.last_close, lp.prev_close, lp.last_date
        FROM company c
        JOIN sector s ON s.sector_id = c.sector_id
        LEFT JOIN """ + LAST_TWO_PRICES + " lp ON lp.ticker = c.ticker ";

    public List<Company> searchCompanies(String text) throws SQLException {
        String pattern = "%" + (text == null ? "" : text.trim()) + "%";
        return runQuery(COMPANY_SQL + """
            WHERE c.ticker ILIKE ? OR c.company_name ILIKE ? OR s.sector_name ILIKE ?
            ORDER BY c.ticker
            """, StockDao::toCompany, pattern, pattern, pattern);
    }

    public Optional<Company> company(String ticker) throws SQLException {
        return runQuery(COMPANY_SQL + "WHERE c.ticker = ?", StockDao::toCompany, ticker).stream().findFirst();
    }

    public void addCompany(String ticker, String name, String exchange, int sectorId) throws SQLException {
        runUpdate("INSERT INTO company (ticker, company_name, exchange, sector_id) VALUES (?, ?, ?, ?)",
                ticker.trim().toUpperCase(), name.trim(), exchange.trim().toUpperCase(), sectorId);
    }

    public void updateCompany(String ticker, String name, String exchange, int sectorId) throws SQLException {
        runUpdate("UPDATE company SET company_name = ?, exchange = ?, sector_id = ? WHERE ticker = ?",
                name.trim(), exchange.trim().toUpperCase(), sectorId, ticker);
    }

    public void deleteCompany(String ticker) throws SQLException {
        runUpdate("DELETE FROM company WHERE ticker = ?", ticker);
    }

    private static PricePoint toPrice(ResultSet result) throws SQLException {
        return new PricePoint(result.getString("ticker"), readDate(result, "price_date"), result.getDouble("open_price"),
                result.getDouble("close_price"), result.getDouble("high_price"), result.getDouble("low_price"), result.getLong("volume"));
    }

    public List<PricePoint> priceHistory(String ticker, LocalDate from, LocalDate to) throws SQLException {
        return runQuery("""
            SELECT * FROM PriceHistory
            WHERE ticker = ? AND price_date BETWEEN ? AND ?
            ORDER BY price_date
            """, StockDao::toPrice, ticker, from, to);
    }

    public Optional<PricePoint> priceOnOrBefore(String ticker, LocalDate date) throws SQLException {
        return runQuery("""
            SELECT * FROM PriceHistory WHERE ticker = ? AND price_date <= ?
            ORDER BY price_date DESC LIMIT 1
            """, StockDao::toPrice, ticker, date).stream().findFirst();
    }

    public LocalDate latestPriceDate() throws SQLException {
        List<LocalDate> dates = runQuery("SELECT MAX(price_date) AS d FROM PriceHistory", result -> readDate(result, "d"));
        return dates.isEmpty() || dates.get(0) == null ? LocalDate.now() : dates.get(0);
    }

    public void upsertPrice(PricePoint point) throws SQLException {
        runUpdate(SAVE_PRICE_SQL, point.ticker(), point.date(), point.open(), point.high(), point.low(), point.close(), (int) point.volume());
    }

    public void deletePrice(String ticker, LocalDate date) throws SQLException {
        runUpdate("DELETE FROM PriceHistory WHERE ticker = ? AND price_date = ?", ticker, date);
    }

    private static final String SAVE_PRICE_SQL = """
        INSERT INTO PriceHistory (ticker, price_date, open_price, high_price, low_price, close_price, volume)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (ticker, price_date) DO UPDATE
          SET open_price = EXCLUDED.open_price, high_price = EXCLUDED.high_price,
              low_price = EXCLUDED.low_price, close_price = EXCLUDED.close_price,
              volume = EXCLUDED.volume
        """;

    public int importPricesCsv(Path file) throws Exception {
        try (Connection conn = connector.connect(); BufferedReader reader = Files.newBufferedReader(file)) {
            conn.setAutoCommit(false);
            int count = 0;
            try (PreparedStatement stmt = conn.prepareStatement(SAVE_PRICE_SQL)) {
                String line;
                int lineNo = 0;
                while ((line = reader.readLine()) != null) {
                    lineNo++;
                    if (line.isBlank()) continue;
                    String[] cols = line.split(",");
                    if (lineNo == 1 && !cols[1].trim().matches("\\d{4}-\\d{2}-\\d{2}")) continue;
                    if (cols.length < 7) throw new IllegalArgumentException("Line " + lineNo + ": expected 7 columns");
                    fillParams(stmt, cols[0].trim().toUpperCase(), LocalDate.parse(cols[1].trim()),
                            Double.parseDouble(cols[2]), Double.parseDouble(cols[3]), Double.parseDouble(cols[4]),
                            Double.parseDouble(cols[5]), Integer.parseInt(cols[6].trim()));
                    stmt.addBatch();
                    count++;
                }
                stmt.executeBatch();
                conn.commit();
                return count;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private static Portfolio toPortfolio(ResultSet result) throws SQLException {
        return new Portfolio(result.getInt("portfolio_id"), result.getInt("user_id"), result.getString("name"),
                readDate(result, "created_date"));
    }

    public List<Portfolio> portfolios(int userId) throws SQLException {
        return runQuery("SELECT * FROM portfolio WHERE user_id = ? ORDER BY created_date, portfolio_id",
                StockDao::toPortfolio, userId);
    }

    public Portfolio createPortfolio(int userId, String name) throws SQLException {
        return runQuery("INSERT INTO Portfolio (portfolio_id, user_id, name, created_date) VALUES ("
                        + nextIdSql("Portfolio", "portfolio_id") + ", ?, ?, CURRENT_DATE) RETURNING *",
                StockDao::toPortfolio, userId, name.trim()).get(0);
    }

    public void renamePortfolio(int portfolioId, String name) throws SQLException {
        runUpdate("UPDATE portfolio SET name = ? WHERE portfolio_id = ?", name.trim(), portfolioId);
    }

    public void deletePortfolio(int portfolioId) throws SQLException {
        runUpdate("DELETE FROM portfolio WHERE portfolio_id = ?", portfolioId);
    }

    private static final String HOLDING_SQL = """
        SELECT h.portfolio_id, p.name AS portfolio_name, h.ticker, c.company_name, s.sector_name,
               h.net_shares, h.avg_cost, lp.last_close, lp.prev_close
        FROM """ + NET_HOLDINGS + """
         h
        JOIN portfolio p ON p.portfolio_id = h.portfolio_id
        JOIN company c   ON c.ticker = h.ticker
        JOIN sector s    ON s.sector_id = c.sector_id
        LEFT JOIN """ + LAST_TWO_PRICES + " lp ON lp.ticker = h.ticker ";

    private static Holding toHolding(ResultSet result) throws SQLException {
        return new Holding(result.getInt("portfolio_id"), result.getString("portfolio_name"), result.getString("ticker"),
                result.getString("company_name"), result.getString("sector_name"), result.getLong("net_shares"),
                result.getDouble("avg_cost"), result.getDouble("last_close"), result.getDouble("prev_close"));
    }

    public List<Holding> holdings(int portfolioId) throws SQLException {
        return runQuery(HOLDING_SQL + "WHERE h.portfolio_id = ? AND h.net_shares > 0 ORDER BY h.net_shares * lp.last_close DESC",
                StockDao::toHolding, portfolioId);
    }

    public List<Holding> holdingsForUser(int userId) throws SQLException {
        return runQuery(HOLDING_SQL + "WHERE p.user_id = ? AND h.net_shares > 0 ORDER BY p.name, h.ticker",
                StockDao::toHolding, userId);
    }

    public long sharesHeld(int portfolioId, String ticker) throws SQLException {
        List<Long> totals = runQuery("""
            SELECT COALESCE(SUM(CASE WHEN trade_type = 'buy' THEN shares ELSE -shares END), 0) AS q
            FROM trade WHERE portfolio_id = ? AND ticker = ?
            """, result -> result.getLong("q"), portfolioId, ticker);
        return totals.get(0);
    }

    public List<ValuePoint> portfolioValueSeries(int portfolioId, LocalDate from) throws SQLException {
        return runQuery("""
            SELECT ph.price_date, SUM(q.qty * ph.close_price) AS value
            FROM PriceHistory ph
            JOIN LATERAL (
                SELECT SUM(CASE WHEN t.trade_type = 'buy' THEN t.shares ELSE -t.shares END) AS qty
                FROM trade t
                WHERE t.portfolio_id = ? AND t.ticker = ph.ticker AND t.trade_date <= ph.price_date
            ) q ON q.qty IS NOT NULL
            WHERE ph.price_date >= ?
            GROUP BY ph.price_date
            ORDER BY ph.price_date
            """, result -> new ValuePoint(readDate(result, "price_date"), result.getDouble("value")), portfolioId, from);
    }

    private static Trade toTrade(ResultSet result) throws SQLException {
        return new Trade(result.getInt("trade_id"), result.getInt("portfolio_id"), result.getString("ticker"),
                result.getString("trade_type"), result.getInt("shares"), result.getDouble("price_per_share"),
                readDate(result, "trade_date"));
    }

    public List<Trade> trades(int portfolioId) throws SQLException {
        return runQuery("SELECT * FROM trade WHERE portfolio_id = ? ORDER BY trade_date DESC, trade_id DESC",
                StockDao::toTrade, portfolioId);
    }

    public void recordTrade(int portfolioId, String ticker, String type, int shares,
                            double price, LocalDate date) throws SQLException {
        if (date.isAfter(LocalDate.now())) {
            throw new SQLException("The trade date " + date + " is in the future.");
        }
        try (Connection conn = connector.connect()) {
            conn.setAutoCommit(false);
            try {
                lockPortfolioRow(conn, portfolioId);
                if ("sell".equals(type)) {
                    try (PreparedStatement stmt = conn.prepareStatement("""
                            SELECT COALESCE(SUM(CASE WHEN trade_type = 'buy' THEN shares ELSE -shares END), 0)
                            FROM Trade WHERE portfolio_id = ? AND ticker = ? AND trade_date <= ?
                            """)) {
                        fillParams(stmt, portfolioId, ticker, date);
                        try (ResultSet result = stmt.executeQuery()) {
                            result.next();
                            long heldShares = result.getLong(1);
                            if (shares > heldShares) {
                                throw new SQLException("You only hold " + heldShares + " shares of " + ticker
                                        + " in this portfolio on " + date + ", so you can't sell " + shares + ".");
                            }
                        }
                    }
                }
                try (PreparedStatement insertStmt = conn.prepareStatement(
                        "INSERT INTO Trade (trade_id, portfolio_id, ticker, trade_type, shares, price_per_share, trade_date) "
                        + "VALUES (" + nextIdSql("Trade", "trade_id") + ", ?, ?, ?, ?, ?, ?)")) {
                    fillParams(insertStmt, portfolioId, ticker, type, shares, price, date);
                    insertStmt.executeUpdate();
                }
                checkNoNegativeShares(conn, portfolioId, ticker);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public void deleteTrade(int tradeId) throws SQLException {
        try (Connection conn = connector.connect()) {
            conn.setAutoCommit(false);
            try {
                int portfolioId;
                String ticker;
                try (PreparedStatement stmt = conn.prepareStatement("SELECT portfolio_id, ticker FROM Trade WHERE trade_id = ?")) {
                    stmt.setInt(1, tradeId);
                    try (ResultSet result = stmt.executeQuery()) {
                        if (!result.next()) { conn.rollback(); return; }
                        portfolioId = result.getInt(1);
                        ticker = result.getString(2);
                    }
                }
                lockPortfolioRow(conn, portfolioId);
                try (PreparedStatement deleteStmt = conn.prepareStatement("DELETE FROM Trade WHERE trade_id = ?")) {
                    deleteStmt.setInt(1, tradeId);
                    deleteStmt.executeUpdate();
                }
                checkNoNegativeShares(conn, portfolioId, ticker);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private static void lockPortfolioRow(Connection conn, int portfolioId) throws SQLException {
        try (PreparedStatement lockStmt = conn.prepareStatement("SELECT 1 FROM Portfolio WHERE portfolio_id = ? FOR UPDATE")) {
            lockStmt.setInt(1, portfolioId);
            lockStmt.executeQuery().close();
        }
    }

    private static void checkNoNegativeShares(Connection conn, int portfolioId, String ticker) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("""
                SELECT trade_date, running FROM (
                    SELECT trade_date,
                           SUM(CASE WHEN trade_type = 'buy' THEN shares ELSE -shares END)
                               OVER (ORDER BY trade_date, trade_type, trade_id) AS running
                    FROM Trade WHERE portfolio_id = ? AND ticker = ?) t
                WHERE running < 0 ORDER BY trade_date LIMIT 1
                """)) {
            fillParams(stmt, portfolioId, ticker);
            try (ResultSet result = stmt.executeQuery()) {
                if (result.next()) {
                    throw new SQLException("Not allowed: this would leave " + result.getLong("running") + " shares of "
                            + ticker + " on " + readDate(result, "trade_date") + ", so a later sell would no longer be covered.");
                }
            }
        }
    }

    public List<Watchlist> watchlists(int userId) throws SQLException {
        return runQuery("""
            SELECT w.*, COUNT(wi.ticker) AS n
            FROM watchlist w LEFT JOIN WatchlistItem wi ON wi.watchlist_id = w.watchlist_id
            WHERE w.user_id = ?
            GROUP BY w.watchlist_id ORDER BY w.created_date, w.watchlist_id
            """, result -> new Watchlist(result.getInt("watchlist_id"), result.getInt("user_id"), result.getString("name"),
                readDate(result, "created_date"), result.getInt("n")), userId);
    }

    public void createWatchlist(int userId, String name) throws SQLException {
        runUpdate("INSERT INTO Watchlist (watchlist_id, user_id, name, created_date) VALUES ("
                + nextIdSql("Watchlist", "watchlist_id") + ", ?, ?, CURRENT_DATE)", userId, name.trim());
    }

    public void renameWatchlist(int watchlistId, String name) throws SQLException {
        runUpdate("UPDATE watchlist SET name = ? WHERE watchlist_id = ?", name.trim(), watchlistId);
    }

    public void deleteWatchlist(int watchlistId) throws SQLException {
        runUpdate("DELETE FROM watchlist WHERE watchlist_id = ?", watchlistId);
    }

    public List<WatchlistItem> watchlistItems(int watchlistId) throws SQLException {
        return runQuery("""
            SELECT wi.watchlist_id, wi.ticker, wi.date_added, c.company_name, lp.last_close, lp.prev_close
            FROM WatchlistItem wi
            JOIN company c ON c.ticker = wi.ticker
            LEFT JOIN """ + LAST_TWO_PRICES + """
             lp ON lp.ticker = wi.ticker
            WHERE wi.watchlist_id = ?
            ORDER BY wi.date_added DESC, wi.ticker
            """, result -> new WatchlistItem(result.getInt("watchlist_id"), result.getString("ticker"), readDate(result, "date_added"),
                result.getString("company_name"), result.getDouble("last_close"), result.getDouble("prev_close")), watchlistId);
    }

    public void addToWatchlist(int watchlistId, String ticker) throws SQLException {
        runUpdate("INSERT INTO WatchlistItem (watchlist_id, ticker, date_added) VALUES (?, ?, CURRENT_DATE)", watchlistId, ticker);
    }

    public void removeFromWatchlist(int watchlistId, String ticker) throws SQLException {
        runUpdate("DELETE FROM WatchlistItem WHERE watchlist_id = ? AND ticker = ?", watchlistId, ticker);
    }

    public List<SectorTarget> sectorTargets(int portfolioId, boolean allSectors) throws SQLException {
        return runQuery("""
            WITH alloc AS (
                SELECT c.sector_id, SUM(h.net_shares * lp.last_close) AS v
                FROM """ + NET_HOLDINGS + """
                 h
                JOIN company c ON c.ticker = h.ticker
                JOIN """ + LAST_TWO_PRICES + """
                 lp ON lp.ticker = h.ticker
                WHERE h.portfolio_id = ? AND h.net_shares > 0
                GROUP BY c.sector_id),
            tot AS (SELECT COALESCE(SUM(v), 0) AS t FROM alloc)
            SELECT s.sector_id, s.sector_name, st.target_percent,
                   COALESCE(a.v, 0) AS actual_value,
                   CASE WHEN tot.t > 0 THEN COALESCE(a.v, 0) / tot.t * 100 ELSE 0 END AS actual_pct
            FROM sector s
            CROSS JOIN tot
            LEFT JOIN alloc a ON a.sector_id = s.sector_id
            LEFT JOIN SectorTarget st ON st.sector_id = s.sector_id AND st.portfolio_id = ?
            WHERE ? OR a.v IS NOT NULL OR st.target_percent IS NOT NULL
            ORDER BY actual_pct DESC, st.target_percent DESC NULLS LAST, s.sector_name
            """, result -> new SectorTarget(portfolioId, result.getInt("sector_id"), result.getString("sector_name"),
                readNullableDouble(result, "target_percent"), result.getDouble("actual_pct"), result.getDouble("actual_value")),
                portfolioId, portfolioId, allSectors);
    }

    public void saveSectorTargets(int portfolioId, Map<Integer, Double> targets) throws SQLException {
        double total = 0;
        for (Double pct : targets.values()) {
            if (pct == null) continue;
            if (pct < 0 || pct > 100) throw new SQLException("Each target must be between 0 and 100 percent.");
            total += pct;
        }
        if (total > 100) {
            throw new SQLException(String.format("Sector targets would total %.1f%%; they can add up to at most 100%%.", total));
        }
        try (Connection conn = connector.connect()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement deleteStmt = conn.prepareStatement("DELETE FROM SectorTarget WHERE portfolio_id = ?")) {
                    deleteStmt.setInt(1, portfolioId);
                    deleteStmt.executeUpdate();
                }
                try (PreparedStatement insertStmt = conn.prepareStatement(
                        "INSERT INTO SectorTarget (portfolio_id, sector_id, target_percent) VALUES (?, ?, ?)")) {
                    for (Map.Entry<Integer, Double> entry : targets.entrySet()) {
                        if (entry.getValue() == null || entry.getValue() <= 0) continue;
                        fillParams(insertStmt, portfolioId, entry.getKey(), entry.getValue());
                        insertStmt.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public List<AllocationRow> allocationCheck(int userId) throws SQLException {
        List<AllocationRow> rows = new ArrayList<>();
        for (Portfolio portfolio : portfolios(userId)) {
            for (SectorTarget target : sectorTargets(portfolio.portfolioId(), false)) {
                rows.add(new AllocationRow(portfolio.name(), target.sectorName(), target.actualPercent(), target.targetPercent()));
            }
        }
        return rows;
    }

    public List<SectorPerformance> sectorPerformance(LocalDate from, LocalDate to) throws SQLException {
        return runQuery("""
            WITH f AS (SELECT DISTINCT ON (ticker) ticker, close_price AS close FROM PriceHistory
                       WHERE price_date >= ? ORDER BY ticker, price_date),
                 l AS (SELECT DISTINCT ON (ticker) ticker, close_price AS close FROM PriceHistory
                       WHERE price_date <= ? ORDER BY ticker, price_date DESC)
            SELECT s.sector_name, COUNT(*) AS n, AVG((l.close - f.close) / f.close * 100) AS pct
            FROM f JOIN l ON l.ticker = f.ticker
            JOIN company c ON c.ticker = f.ticker
            JOIN sector s ON s.sector_id = c.sector_id
            GROUP BY s.sector_name
            ORDER BY pct DESC
            """, result -> new SectorPerformance(result.getString("sector_name"), result.getInt("n"), result.getDouble("pct")),
                from, to);
    }

    public List<Company> watchedNeverTraded(int userId) throws SQLException {
        return runQuery(COMPANY_SQL + """
            WHERE c.ticker IN (SELECT wi.ticker FROM watchlist w
                               JOIN WatchlistItem wi ON wi.watchlist_id = w.watchlist_id
                               WHERE w.user_id = ?)
              AND NOT EXISTS (SELECT 1 FROM trade t JOIN portfolio p ON p.portfolio_id = t.portfolio_id
                              WHERE p.user_id = ? AND t.ticker = c.ticker AND t.trade_type = 'buy')
            ORDER BY c.ticker
            """, StockDao::toCompany, userId, userId);
    }

    public List<Portfolio> portfoliosCoveringAllTargets(int userId) throws SQLException {
        return runQuery("""
            SELECT p.*
            FROM Portfolio p
            WHERE p.user_id = ?
              AND EXISTS (SELECT * FROM SectorTarget st0
                          WHERE st0.portfolio_id = p.portfolio_id)
              AND NOT EXISTS (
                  SELECT * FROM SectorTarget st
                  WHERE st.portfolio_id = p.portfolio_id
                    AND NOT EXISTS (
                        SELECT * FROM Trade t, Company c
                        WHERE t.portfolio_id = p.portfolio_id
                          AND t.ticker = c.ticker
                          AND c.sector_id = st.sector_id
                          AND t.trade_type = 'buy'))
            ORDER BY p.name
            """, StockDao::toPortfolio, userId);
    }
}