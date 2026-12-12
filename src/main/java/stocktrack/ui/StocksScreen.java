package stocktrack.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public final class StocksScreen extends HBox {
    private final MainScreen mainScreen;
    private final StockDao stockDao;
    private final TextField search = new TextField();
    private final ListView<Company> list = new ListView<>();
    private final VBox detail = new VBox(20);
    private Company selectedCompany;
    private LocalDate latestDate;

    public StocksScreen(MainScreen mainScreen, String ticker) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();
        getStyleClass().add("stocks-root");

        search.setPromptText("Search ticker, company or sector");
        search.getStyleClass().add("search");
        search.textProperty().addListener((obs, oldVal, newVal) -> runSearch());
        list.getStyleClass().add("company-list");
        list.setCellFactory(listView -> new CompanyCell());
        list.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, company) -> { if (company != null) show(company); });
        VBox.setVgrow(list, Priority.ALWAYS);
        VBox left = new VBox(12, UiKit.label("Stocks", "page-title"), search, list);
        left.setPadding(new Insets(28, 16, 20, 24));
        left.setMinWidth(290);
        left.setMaxWidth(290);
        left.getStyleClass().add("list-pane");

        detail.setPadding(new Insets(28, 32, 32, 28));
        ScrollPane right = UiKit.scroll(detail);
        HBox.setHgrow(right, Priority.ALWAYS);
        getChildren().addAll(left, right);

        try { latestDate = stockDao.latestPriceDate(); } catch (Exception e) { latestDate = LocalDate.now(); }
        runSearch();
        if (ticker != null) {
            list.getItems().stream().filter(company -> company.ticker().equals(ticker)).findFirst()
                    .ifPresent(company -> { list.getSelectionModel().select(company); list.scrollTo(company); });
        } else if (!list.getItems().isEmpty()) {
            list.getSelectionModel().select(0);
        }
    }

    private void runSearch() {
        try {
            String keep = selectedCompany == null ? null : selectedCompany.ticker();
            List<Company> found = stockDao.searchCompanies(search.getText());
            list.getItems().setAll(found);
            if (keep != null) found.stream().filter(company -> company.ticker().equals(keep)).findFirst()
                    .ifPresent(company -> list.getSelectionModel().select(company));
        } catch (Exception e) {
            UiKit.error("Search failed", e);
        }
    }

    private void show(Company company) {
        selectedCompany = company;
        detail.getChildren().clear();

        Label ticker = UiKit.label(company.ticker(), "ticker-title");
        Label name = UiKit.label(company.companyName(), "company-name");
        Label meta = UiKit.label(company.sectorName() + "  ·  " + company.exchange(), "muted");
        MenuButton watch = new MenuButton("Add to watchlist");
        watch.getStyleClass().add("secondary");
        try {
            List<Watchlist> userLists = stockDao.watchlists(mainScreen.user().userId());
            if (userLists.isEmpty()) {
                MenuItem emptyItem = new MenuItem("No watchlists yet. Create one on the Watchlists screen.");
                emptyItem.setDisable(true);
                watch.getItems().add(emptyItem);
            }
            for (Watchlist watchlist : userLists) {
                MenuItem menuItem = new MenuItem(watchlist.name());
                menuItem.setOnAction(e -> {
                    if (UiKit.tryAction("Couldn't add to watchlist", () -> stockDao.addToWatchlist(watchlist.watchlistId(), company.ticker()))) {
                        mainScreen.showToast("Added " + company.ticker() + " to \"" + watchlist.name() + "\"");
                    }
                });
                watch.getItems().add(menuItem);
            }
        } catch (Exception e) { watch.setDisable(true); }
        HBox header = UiKit.row(14, new VBox(2, UiKit.row(12, ticker, name), meta), UiKit.spacer(), watch);

        TableView<PricePoint> history = buildHistoryTable();
        GridPane stats = new GridPane();
        stats.setHgap(36);
        stats.setVgap(10);
        DatePicker from = new DatePicker();
        DatePicker to = new DatePicker(latestDate);
        PriceGraph[] chartRef = new PriceGraph[1];
        chartRef[0] = new PriceGraph(range -> {
            from.setValue(range.startFrom(latestDate));
            to.setValue(latestDate);
            loadPrices(company, chartRef[0], from.getValue(), to.getValue(), history, stats);
        });
        PriceGraph chart = chartRef[0];
        from.setValue(chart.range().startFrom(latestDate));
        Button apply = UiKit.button("Show range", "ghost");
        apply.setOnAction(e -> {
            if (from.getValue() == null || to.getValue() == null || from.getValue().isAfter(to.getValue())) {
                UiKit.error("Date range", "Pick a start date on or before the end date.");
                return;
            }
            loadPrices(company, chart, from.getValue(), to.getValue(), history, stats);
        });
        from.setPrefWidth(135);
        to.setPrefWidth(135);
        VBox custom = new VBox(6, UiKit.label("Custom date range", "field-label"),
                UiKit.row(8, from, UiKit.label("to", "muted"), to, apply));

        VBox chartCard = UiKit.card(chart, custom);
        HBox.setHgrow(chartCard, Priority.ALWAYS);
        VBox tradeCard = buildTradePanel(company);

        loadPrices(company, chart, from.getValue(), to.getValue(), history, stats);

        detail.getChildren().addAll(header, new HBox(20, chartCard, tradeCard),
                UiKit.card(UiKit.label("Key statistics", "section-title"), stats),
                UiKit.section("Price history", history));
    }

    private void loadPrices(Company company, PriceGraph chart, LocalDate from, LocalDate to,
                            TableView<PricePoint> history, GridPane stats) {
        try {
            List<PricePoint> points = stockDao.priceHistory(company.ticker(), from, to);
            chart.setChangeSuffix(from.format(UiKit.DATE) + " – " + to.format(UiKit.DATE));
            chart.setData(points.stream().map(PricePoint::date).toList(), points.stream().map(PricePoint::close).toList());
            List<PricePoint> newestFirst = new java.util.ArrayList<>(points);
            java.util.Collections.reverse(newestFirst);
            history.getItems().setAll(newestFirst);
            history.setPrefHeight(Math.min(420, 44 + points.size() * 36.0));

            stats.getChildren().clear();
            if (!points.isEmpty()) {
                PricePoint lastPoint = points.get(points.size() - 1);
                double rangeHigh = points.stream().mapToDouble(PricePoint::high).max().orElse(0);
                double rangeLow = points.stream().mapToDouble(PricePoint::low).min().orElse(0);
                double avgVolume = points.stream().mapToLong(PricePoint::volume).average().orElse(0);
                addStat(stats, 0, "Open", UiKit.money(lastPoint.open()));
                addStat(stats, 1, "High", UiKit.money(lastPoint.high()));
                addStat(stats, 2, "Low", UiKit.money(lastPoint.low()));
                addStat(stats, 3, "Close", UiKit.money(lastPoint.close()));
                addStat(stats, 4, "Volume", String.format("%,d", lastPoint.volume()));
                addStat(stats, 5, "Range high", UiKit.money(rangeHigh));
                addStat(stats, 6, "Range low", UiKit.money(rangeLow));
                addStat(stats, 7, "Avg volume", String.format("%,.0f", avgVolume));
            }
        } catch (Exception e) {
            UiKit.error("Couldn't load prices", e);
        }
    }

    private static void addStat(GridPane grid, int index, String name, String value) {
        grid.add(new VBox(2, UiKit.label(name, "muted"), UiKit.label(value, "bold")), index % 4, index / 4);
    }

    private TableView<PricePoint> buildHistoryTable() {
        TableView<PricePoint> historyTable = new TableView<>();
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        historyTable.getColumns().add(DashboardScreen.textColumn("Date", point -> point.date().format(UiKit.DATE), null));
        historyTable.getColumns().add(DashboardScreen.numberColumn("Open", PricePoint::open, UiKit::money, false));
        historyTable.getColumns().add(DashboardScreen.numberColumn("High", PricePoint::high, UiKit::money, false));
        historyTable.getColumns().add(DashboardScreen.numberColumn("Low", PricePoint::low, UiKit::money, false));
        historyTable.getColumns().add(DashboardScreen.numberColumn("Close", PricePoint::close, UiKit::money, false));
        historyTable.getColumns().add(DashboardScreen.numberColumn("Volume", point -> (double) point.volume(), num -> String.format("%,.0f", num), false));
        historyTable.setPlaceholder(UiKit.empty("No prices in this range"));
        return historyTable;
    }

    private VBox buildTradePanel(Company company) {
        ToggleGroup sideGroup = new ToggleGroup();
        ToggleButton buy = new ToggleButton("Buy");
        ToggleButton sell = new ToggleButton("Sell");
        buy.setToggleGroup(sideGroup);
        sell.setToggleGroup(sideGroup);
        buy.setSelected(true);
        buy.getStyleClass().addAll("side-toggle", "buy");
        sell.getStyleClass().addAll("side-toggle", "sell");
        buy.setMaxWidth(Double.MAX_VALUE);
        sell.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(buy, Priority.ALWAYS);
        HBox.setHgrow(sell, Priority.ALWAYS);
        sideGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> { if (newVal == null) oldVal.setSelected(true); });

        Label owned = UiKit.label("", "muted");
        PortfolioDropdown portfolioMenu = new PortfolioDropdown(mainScreen, selected -> updateOwned(owned, selected, company));
        portfolioMenu.setMaxWidth(Double.MAX_VALUE);

        TextField shares = new TextField();
        shares.setPromptText("0");
        TextField price = new TextField(String.format("%.2f", company.lastClose()));
        DatePicker date = new DatePicker(latestDate);
        date.setMaxWidth(Double.MAX_VALUE);
        date.valueProperty().addListener((obs, oldVal, newDate) -> {
            if (newDate == null) return;
            try {
                Optional<PricePoint> closest = stockDao.priceOnOrBefore(company.ticker(), newDate);
                closest.ifPresent(point -> price.setText(String.format("%.2f", point.close())));
            } catch (Exception ignored) { }
        });

        Label estimate = UiKit.label("Estimated total  " + UiKit.money(0), "bold");
        Runnable recalc = () -> {
            int qty = parseInt(shares.getText());
            double unitPrice = parseDouble(price.getText());
            estimate.setText("Estimated total  " + UiKit.money(qty * unitPrice));
        };
        shares.textProperty().addListener((obs, oldVal, newVal) -> recalc.run());
        price.textProperty().addListener((obs, oldVal, newVal) -> recalc.run());

        Button submit = UiKit.button("Review order", "primary", "wide");
        submit.setOnAction(e -> {
            Portfolio selected = portfolioMenu.getValue();
            if (selected == null) { UiKit.error("No portfolio", "Create a portfolio on the Portfolio screen first."); return; }
            int qty = parseInt(shares.getText());
            double unitPrice = parseDouble(price.getText());
            if (qty <= 0) { UiKit.error("Shares", "Enter a whole number of shares greater than 0."); return; }
            if (unitPrice <= 0) { UiKit.error("Price", "Enter a price greater than 0."); return; }
            if (date.getValue() == null) { UiKit.error("Date", "Pick the trade date."); return; }
            String type = sell.isSelected() ? "sell" : "buy";
            String summary = String.format("%s %d shares of %s at %s on %s\nPortfolio: %s\nTotal: %s",
                    type.equals("buy") ? "Buy" : "Sell", qty, company.ticker(), UiKit.money(unitPrice),
                    date.getValue().format(UiKit.DATE), selected.name(), UiKit.money(qty * unitPrice));
            if (!UiKit.confirm("Confirm order", summary)) return;
            if (UiKit.tryAction("Order rejected", () -> stockDao.recordTrade(selected.portfolioId(), company.ticker(), type, qty, unitPrice, date.getValue()))) {
                shares.clear();
                updateOwned(owned, selected, company);
                mainScreen.showToast((type.equals("buy") ? "Bought " : "Sold ") + qty + " share" + (qty == 1 ? "" : "s")
                        + " of " + company.ticker() + " in \"" + selected.name() + "\"");
            }
        });
        submit.disableProperty().bind(portfolioMenu.valueProperty().isNull());

        updateOwned(owned, portfolioMenu.getValue(), company);
        VBox card = UiKit.card(
                UiKit.label("Trade " + company.ticker(), "section-title"),
                new HBox(6, buy, sell),
                field("Portfolio", portfolioMenu), owned,
                field("Shares", shares), field("Price per share", price), field("Trade date", date),
                new Separator(), estimate, submit,
                UiKit.label("Sells can't exceed the shares you hold, now or on any later date.", "fine-print"));
        card.setMinWidth(290);
        card.setMaxWidth(300);
        return card;
    }

    private void updateOwned(Label owned, Portfolio portfolio, Company company) {
        if (portfolio == null) { owned.setText(""); return; }
        try {
            long heldShares = stockDao.sharesHeld(portfolio.portfolioId(), company.ticker());
            owned.setText("You own " + heldShares + " share" + (heldShares == 1 ? "" : "s") + " in this portfolio");
        } catch (Exception e) { owned.setText(""); }
    }

    private static VBox field(String label, javafx.scene.Node control) {
        return new VBox(4, UiKit.label(label, "field-label"), control);
    }

    private static int parseInt(String input) {
        try { return Integer.parseInt(input.trim()); } catch (Exception e) { return 0; }
    }

    private static double parseDouble(String input) {
        try { return Double.parseDouble(input.trim()); } catch (Exception e) { return 0; }
    }

    private static final class CompanyCell extends ListCell<Company> {
        @Override protected void updateItem(Company company, boolean empty) {
            super.updateItem(company, empty);
            if (empty || company == null) { setGraphic(null); setText(null); return; }
            Label tickerLbl = UiKit.label(company.ticker(), "bold");
            Label nameLbl = UiKit.label(company.companyName(), "muted");
            nameLbl.setMaxWidth(140);
            Label priceLbl = UiKit.label(UiKit.money(company.lastClose()), "bold");
            Label changePill = UiKit.colored(UiKit.label(UiKit.pct(company.changePct()), "pill"), company.changePct());
            VBox leftCol = new VBox(1, tickerLbl, nameLbl);
            VBox rightCol = new VBox(3, priceLbl, changePill);
            rightCol.setAlignment(Pos.CENTER_RIGHT);
            HBox row = UiKit.row(6, leftCol, UiKit.spacer(), rightCol);
            setGraphic(row);
            setText(null);
        }
    }
}
