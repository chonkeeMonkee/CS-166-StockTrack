package stocktrack.db;

import stocktrack.model.Entities.*;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class DbTester {
    private static int passed, failed;

    public static void main(String[] args) throws Exception {
        DbConnector connector = new DbConnector();
        StockDao stockDao = new StockDao(connector);
        System.out.println("Connecting to " + connector.url());

        List<User> users = stockDao.users();
        check("users", !users.isEmpty());
        User found = null;
        for (User x : users) {
            if (!stockDao.portfolios(x.userId()).isEmpty() && !stockDao.watchlists(x.userId()).isEmpty()
                    && !stockDao.holdings(stockDao.portfolios(x.userId()).get(0).portfolioId()).isEmpty()) { found = x; break; }
        }
        check("found a test investor (" + (found == null ? "none" : found.username()) + ")", found != null);
        if (found == null) { System.exit(1); }
        final User investor = found;

        check("sectors", !stockDao.sectors().isEmpty());
        List<Company> allCompanies = stockDao.searchCompanies("");
        check("search all companies (" + allCompanies.size() + ")", !allCompanies.isEmpty());
        check("search by sector name", !stockDao.searchCompanies(stockDao.sectors().get(0).sectorName()).isEmpty());
        check("company lookup", stockDao.company("AAPL").isPresent());

        LocalDate lastDay = stockDao.latestPriceDate();
        check("price history", !stockDao.priceHistory("AAPL", lastDay.minusYears(1), lastDay).isEmpty());
        check("price on or before a Sunday", stockDao.priceOnOrBefore("AAPL", lastDay.plusDays(3)).isPresent());

        List<Portfolio> portfolios = stockDao.portfolios(investor.userId());
        check("portfolios", !portfolios.isEmpty());
        Portfolio firstPortfolio = portfolios.get(0);
        List<Holding> holdings = stockDao.holdings(firstPortfolio.portfolioId());
        check("holdings (" + holdings.size() + ")", !holdings.isEmpty());
        check("holdings for user", !stockDao.holdingsForUser(investor.userId()).isEmpty());
        check("value series", !stockDao.portfolioValueSeries(firstPortfolio.portfolioId(), lastDay.minusMonths(3)).isEmpty());
        check("trades", !stockDao.trades(firstPortfolio.portfolioId()).isEmpty());
        check("sector targets", !stockDao.sectorTargets(firstPortfolio.portfolioId(), false).isEmpty());
        check("all sectors for editing", stockDao.sectorTargets(firstPortfolio.portfolioId(), true).size() == stockDao.sectors().size());
        check("allocation check", !stockDao.allocationCheck(investor.userId()).isEmpty());
        check("watchlists", !stockDao.watchlists(investor.userId()).isEmpty());
        check("watchlist items", !stockDao.watchlistItems(stockDao.watchlists(investor.userId()).get(0).watchlistId()).isEmpty());
        int watchlistId = stockDao.watchlists(investor.userId()).get(0).watchlistId();
        expectRejected("duplicate watchlist item rejected", () -> stockDao.addToWatchlist(watchlistId,
                stockDao.watchlistItems(watchlistId).get(0).ticker()));
        check("sector performance", !stockDao.sectorPerformance(lastDay.minusMonths(6), lastDay).isEmpty());
        stockDao.watchedNeverTraded(investor.userId());
        check("watched but never traded runs", true);
        check("portfolios covering all targets (" + stockDao.portfoliosCoveringAllTargets(investor.userId()).size() + ")",
        !stockDao.portfoliosCoveringAllTargets(investor.userId()).isEmpty());

        Portfolio tempPortfolio = stockDao.createPortfolio(investor.userId(), "DbTester temp");
        check("create portfolio", tempPortfolio.portfolioId() > 0);
        stockDao.recordTrade(tempPortfolio.portfolioId(), "AAPL", "buy", 10, 100, lastDay);
        check("buy trade", stockDao.sharesHeld(tempPortfolio.portfolioId(), "AAPL") == 10);
        stockDao.recordTrade(tempPortfolio.portfolioId(), "AAPL", "sell", 4, 110, lastDay);
        check("sell trade", stockDao.sharesHeld(tempPortfolio.portfolioId(), "AAPL") == 6);
        expectRejected("oversell rejected", () -> stockDao.recordTrade(tempPortfolio.portfolioId(), "AAPL", "sell", 7, 110, lastDay));
        int buyId = stockDao.trades(tempPortfolio.portfolioId()).stream().filter(t -> t.tradeType().equals("buy")).findFirst().get().tradeId();
        expectRejected("delete buy that later sell needs rejected", () -> stockDao.deleteTrade(buyId));
        expectRejected("future trade rejected", () -> stockDao.recordTrade(tempPortfolio.portfolioId(), "AAPL", "buy", 1, 100, LocalDate.now().plusDays(2)));
        expectRejected("trade for a ticker that doesn't exist rejected",
        () -> stockDao.recordTrade(tempPortfolio.portfolioId(), "ZZZZ", "buy", 1, 100, lastDay));
        int sectorA = stockDao.sectors().get(0).sectorId(), sectorB = stockDao.sectors().get(1).sectorId();
        stockDao.saveSectorTargets(tempPortfolio.portfolioId(), Map.of(sectorA, 60.0, sectorB, 40.0));
        check("save targets", stockDao.sectorTargets(tempPortfolio.portfolioId(), false).size() >= 2);
        check("portfolio missing a targeted sector is excluded",
        stockDao.portfoliosCoveringAllTargets(investor.userId()).stream()
                .noneMatch(x -> x.portfolioId() == tempPortfolio.portfolioId()));
        expectRejected("targets over 100 rejected", () -> stockDao.saveSectorTargets(tempPortfolio.portfolioId(), Map.of(sectorA, 70.0, sectorB, 40.0)));
        expectRejected("duplicate portfolio name rejected",
                () -> stockDao.createPortfolio(investor.userId(), "DbTester temp"));
        stockDao.renamePortfolio(tempPortfolio.portfolioId(), "DbTester temp 2");
        stockDao.deletePortfolio(tempPortfolio.portfolioId());
        check("delete portfolio cascades", stockDao.trades(tempPortfolio.portfolioId()).isEmpty());

        expectRejected("ticker change rejected", () -> {
            try (var conn = connector.connect(); var stmt = conn.createStatement()) {
                stmt.executeUpdate("UPDATE company SET ticker = 'ZZZZ' WHERE ticker = 'AAPL'");
            }
        });

        int portfolioId = firstPortfolio.portfolioId(), sectorId = sectorA;
        String dayText = "'" + lastDay + "'";
        expectErrorText(connector, "duplicate username message",
                "INSERT INTO Users VALUES (999001, '" + investor.username() + "', 'dbcheck_new@example.com', 'investor', CURRENT_DATE)",
                "That username is already taken. Pick a different one.");
        expectErrorText(connector, "duplicate email message",
                "INSERT INTO Users VALUES (999002, 'dbcheck_new', '" + investor.email() + "', 'investor', CURRENT_DATE)",
                "An account with that email address already exists.");
        expectErrorText(connector, "users_role_check message",
                "INSERT INTO Users VALUES (999003, 'dbcheck_role', 'dbcheck_role@example.com', 'boss', CURRENT_DATE)",
                "A user's role must be investor or admin.");
        expectErrorText(connector, "pricehistory_check message (prices > 0)",
                "INSERT INTO PriceHistory VALUES ('AAPL', '2000-01-03', -1, 10, -2, 5, 100)",
                "Open, high, low and close prices must all be greater than 0.");
        expectErrorText(connector, "pricehistory_check1 message (open within low/high)",
                "INSERT INTO PriceHistory VALUES ('AAPL', '2000-01-03', 100, 90, 95, 92, 100)",
                "The open price must be between the low and high prices (low <= open <= high).");
        expectErrorText(connector, "pricehistory_check2 message (close within low/high)",
                "INSERT INTO PriceHistory VALUES ('AAPL', '2000-01-03', 92, 95, 90, 99, 100)",
                "The close price must be between the low and high prices (low <= close <= high).");
        expectErrorText(connector, "pricehistory_volume_check message",
                "INSERT INTO PriceHistory VALUES ('AAPL', '2000-01-03', 92, 95, 90, 93, -5)",
                "Volume can't be negative.");
        expectErrorText(connector, "trade_price_per_share_check message",
                "INSERT INTO Trade VALUES (999001, " + portfolioId + ", 'AAPL', 'buy', 1, 0, " + dayText + ")",
                "The price per share must be greater than 0.");
        expectErrorText(connector, "trade_shares_check message",
                "INSERT INTO Trade VALUES (999002, " + portfolioId + ", 'AAPL', 'buy', 0, 10, " + dayText + ")",
                "The number of shares must be greater than 0.");
        expectErrorText(connector, "trade_trade_type_check message",
                "INSERT INTO Trade VALUES (999003, " + portfolioId + ", 'AAPL', 'hold', 1, 10, " + dayText + ")",
                "A trade must be either a buy or a sell.");
        expectErrorText(connector, "sectortarget_target_percent_check message",
                "INSERT INTO SectorTarget VALUES (" + portfolioId + ", " + sectorId + ", 150)",
                "A sector target must be between 0% and 100%.");

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    interface TestStep { void run() throws Exception; }

    private static void check(String name, boolean ok) {
        if (ok) passed++; else failed++;
        System.out.println((ok ? "  PASS  " : "  FAIL  ") + name);
    }

    private static void expectRejected(String name, TestStep action) {
        try {
            action.run();
            check(name + " (was NOT rejected)", false);
        } catch (Exception e) {
            check(name + " -> \"" + StockDao.friendly(e) + "\"", e instanceof SQLException);
        }
    }

    private static void expectErrorText(DbConnector connector, String name, String sql, String expected) {
        try (Connection conn = connector.connect()) {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                stmt.executeUpdate(sql);
                check(name + " (was NOT rejected)", false);
            } catch (SQLException e) {
                String actual = StockDao.friendly(e);
                check(name + " -> \"" + actual + "\"", actual.equals(expected));
                if (!actual.equals(expected)) System.out.println("        expected: \"" + expected + "\"");
            } finally {
                conn.rollback();
            }
        } catch (SQLException e) {
            check(name + " (couldn't connect: " + StockDao.friendly(e) + ")", false);
        }
    }
}
