package stocktrack.ui;

import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public final class ReportsScreen extends ScrollPane {
    private final MainScreen mainScreen;
    private final StockDao stockDao;
    private final LocalDate latestDate;

    public ReportsScreen(MainScreen mainScreen) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();
        LocalDate lastDay;
        try { lastDay = stockDao.latestPriceDate(); } catch (Exception e) { lastDay = LocalDate.now(); }
        latestDate = lastDay;
        setFitToWidth(true);
        getStyleClass().add("page-scroll");

        setContent(UiKit.page("Reports",
                gainLoss(),
                new HBox(22, grow(bestSector()), grow(watchedNeverTraded())),
                allocation(),
                coveringAllTargets(),
                priceOnDate()));
    }

    private static VBox grow(VBox num) { HBox.setHgrow(num, Priority.ALWAYS); num.setMaxWidth(Double.MAX_VALUE); return num; }

    private VBox gainLoss() {
        TableView<Holding> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Portfolio", Holding::portfolioName, "muted-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Symbol", Holding::ticker, "bold-cell"));
        table.getColumns().add(DashboardScreen.numberColumn("Shares", holding -> (double) holding.shares(), num -> String.format("%,.0f", num), false));
        table.getColumns().add(DashboardScreen.numberColumn("Amount paid", Holding::cost, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Current value", Holding::value, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Gain / loss", Holding::gain, UiKit::signedMoney, true));
        table.getColumns().add(DashboardScreen.numberColumn("Gain %", Holding::gainPct, UiKit::pct, true));
        table.setPlaceholder(UiKit.empty("No holdings yet."));
        Label total = UiKit.label("", "bold");
        try {
            List<Holding> holdings = stockDao.holdingsForUser(mainScreen.user().userId());
            table.getItems().setAll(holdings);
            table.setPrefHeight(Math.min(460, 44 + holdings.size() * 38.0));
            double num = holdings.stream().mapToDouble(Holding::value).sum(), cost = holdings.stream().mapToDouble(Holding::cost).sum();
            UiKit.colored(total, num - cost).setText("All portfolios: " + UiKit.money(num) + "   " + UiKit.change(num - cost, cost == 0 ? 0 : (num - cost) / cost * 100));
        } catch (Exception e) { UiKit.error("Gain/loss report failed", e); }
        return UiKit.card(UiKit.label("Gain or loss per holding", "section-title"),
                UiKit.label("Net shares (buys minus sells) × latest close, compared with the amount paid.", "muted"), total, table);
    }

    private VBox bestSector() {
        DatePicker from = new DatePicker(latestDate.minusMonths(3));
        DatePicker to = new DatePicker(latestDate);
        Label best = UiKit.label("", "stat-value");
        CategoryAxis xAxis = new CategoryAxis();
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Avg price change (%)");
        BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefHeight(330);
        chart.getStyleClass().add("bar-report");
        chart.setVerticalGridLinesVisible(false);
        Runnable refresh = () -> {
            if (from.getValue() == null || to.getValue() == null || from.getValue().isAfter(to.getValue())) {
                UiKit.error("Date range", "Pick a start date on or before the end date.");
                return;
            }
            try {
                List<SectorPerformance> rows = stockDao.sectorPerformance(from.getValue(), to.getValue());
                XYChart.Series<String, Number> s = new XYChart.Series<>();
                for (SectorPerformance r : rows) {
                    s.getData().add(new XYChart.Data<>(shortName(r.sectorName()), r.avgChangePct()));
                }
                chart.getData().setAll(List.of(s));
                for (XYChart.Data<String, Number> bar : s.getData()) {
                    if (bar.getNode() != null) {
                        bar.getNode().setStyle("-fx-bar-fill: " + (bar.getYValue().doubleValue() >= 0 ? "#22c55e" : "#f25c45") + ";");
                    }
                }
                if (rows.isEmpty()) {
                    best.getStyleClass().removeAll("up", "down");
                    best.setText("No price data between " + from.getValue().format(UiKit.DATE)
                            + " and " + to.getValue().format(UiKit.DATE));
                } else {
                    SectorPerformance top = rows.get(0);
                    UiKit.colored(best, top.avgChangePct()).setText(top.sectorName() + "  " + UiKit.pct(top.avgChangePct()));
                }
            } catch (Exception e) { UiKit.error("Sector report failed", e); }
        };
        Button goBtn = UiKit.button("Update", "ghost");
        goBtn.setOnAction(e -> refresh.run());
        refresh.run();
        return UiKit.card(UiKit.label("Best-performing sector", "section-title"),
                UiKit.row(8, from, UiKit.label("to", "muted"), to, goBtn), best, chart);
    }

    private static String shortName(String s) {
        return switch (s) {
            case "Information Technology" -> "Tech";
            case "Consumer Discretionary" -> "Cons. Disc.";
            case "Communication Services" -> "Comm.";
            case "Consumer Staples" -> "Staples";
            default -> s;
        };
    }

    private VBox watchedNeverTraded() {
        TableView<Company> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Symbol", Company::ticker, "bold-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Name", Company::companyName, null));
        table.getColumns().add(DashboardScreen.numberColumn("Price", Company::lastClose, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Today", Company::changePct, UiKit::pct, true));
        table.setPlaceholder(UiKit.empty("You've bought everything on your watchlists (or have no watchlists)."));
        table.setRowFactory(tableView -> {
            TableRow<Company> row = new TableRow<>();
            row.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && !row.isEmpty()) mainScreen.openStockPage(row.getItem().ticker()); });
            return row;
        });
        try { table.getItems().setAll(stockDao.watchedNeverTraded(mainScreen.user().userId())); }
        catch (Exception e) { UiKit.error("Watchlist report failed", e); }
        table.setPrefHeight(330);
        return UiKit.card(UiKit.label("Watched but never bought", "section-title"),
                UiKit.label("Companies on your watchlists that you have no buy trades for.", "muted"), table);
    }

    private VBox allocation() {
        TableView<AllocationRow> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Portfolio", AllocationRow::portfolioName, "bold-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Sector", AllocationRow::sectorName, null));
        table.getColumns().add(DashboardScreen.numberColumn("Actual %", AllocationRow::actualPercent, num -> String.format("%.1f%%", num), false));
        table.getColumns().add(DashboardScreen.numberColumn("Target %", r -> r.targetPercent() == null ? null : r.targetPercent(),
                num -> String.format("%.1f%%", num), false));
        table.getColumns().add(DashboardScreen.numberColumn("Difference", r -> r.difference() == null ? null : r.difference(),
                num -> String.format("%+.1f pts", num), false));
        table.setPlaceholder(UiKit.empty("No portfolios with holdings or targets."));
        try {
            List<AllocationRow> rows = stockDao.allocationCheck(mainScreen.user().userId());
            table.getItems().setAll(rows);
            table.setPrefHeight(Math.min(460, 44 + rows.size() * 38.0));
        } catch (Exception e) { UiKit.error("Allocation report failed", e); }
        return UiKit.card(UiKit.label("Allocation check", "section-title"),
                UiKit.label("Actual percent of each portfolio's value per sector, compared with your target_percent.", "muted"), table);
    }

    private VBox coveringAllTargets() {
        TableView<Portfolio> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Portfolio", Portfolio::name, "bold-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Created", p -> p.createdDate().format(UiKit.DATE), "muted-cell"));
        table.setPlaceholder(UiKit.empty("None of your portfolios owns a stock in every sector it targets "
                + "(or you haven't set any targets yet)."));
        try {
            List<Portfolio> rows = stockDao.portfoliosCoveringAllTargets(mainScreen.user().userId());
            table.getItems().setAll(rows);
            table.setPrefHeight(Math.max(140, 44 + rows.size() * 38.0));
        } catch (Exception e) { UiKit.error("Target coverage report failed", e); }
        return UiKit.card(UiKit.label("Portfolios covering every targeted sector", "section-title"),
                UiKit.label("Portfolios that own at least one stock in every sector you set a target for. "
                        + "Portfolios with no targets aren't listed.", "muted"), table);
    }

    private VBox priceOnDate() {
        ComboBox<Company> company = new ComboBox<>();
        try { company.getItems().setAll(stockDao.searchCompanies("")); } catch (Exception ignored) { }
        company.setPromptText("Company");
        company.setPrefWidth(280);
        DatePicker date = new DatePicker(latestDate);
        Label result = UiKit.label("", "stat-value");
        Label note = UiKit.label("", "muted");
        Button goBtn = UiKit.button("Look up", "secondary");
        goBtn.disableProperty().bind(company.valueProperty().isNull().or(date.valueProperty().isNull()));
        goBtn.setOnAction(e -> {
            try {
                Optional<PricePoint> p = stockDao.priceOnOrBefore(company.getValue().ticker(), date.getValue());
                if (p.isEmpty()) { result.setText("No price on or before that date"); note.setText(""); return; }
                result.setText(company.getValue().ticker() + " closed at " + UiKit.money(p.get().close()));
                note.setText(p.get().date().equals(date.getValue())
                        ? "on " + p.get().date().format(UiKit.DATE)
                        : date.getValue().format(UiKit.DATE) + " wasn't a trading day, so this is the close on "
                          + p.get().date().format(UiKit.DATE) + ", the closest earlier trading day.");
            } catch (Exception ex) { UiKit.error("Lookup failed", ex); }
        });
        return UiKit.card(UiKit.label("Price on a date", "section-title"),
                UiKit.row(10, company, date, goBtn), result, note);
    }
}
