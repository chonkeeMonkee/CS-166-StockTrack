package stocktrack.ui;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class DashboardScreen extends ScrollPane {
    private final MainScreen mainScreen;
    private final StockDao stockDao;
    private final PortfolioDropdown portfolioMenu;
    private final PriceGraph chart;
    private final VBox body = new VBox(22);
    private final TableView<Holding> table = new TableView<>();
    private final VBox positions = new VBox(2);
    private final VBox allocation = new VBox(10);
    private final Label dayChange = UiKit.label("", "stat-value");
    private final Label totalReturn = UiKit.label("", "stat-value");
    private final Label costBasis = UiKit.label("", "stat-value");

    public DashboardScreen(MainScreen mainScreen) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();
        setFitToWidth(true);
        getStyleClass().add("page-scroll");

        chart = new PriceGraph(range -> loadChart());
        portfolioMenu = new PortfolioDropdown(mainScreen, portfolio -> load());

        Button add = UiKit.button("New portfolio", "secondary");
        add.setOnAction(e -> UiKit.prompt("New portfolio", "Name:", "").ifPresent(name -> {
            try {
                Portfolio portfolio = stockDao.createPortfolio(mainScreen.user().userId(), name);
                portfolioMenu.reload(portfolio.portfolioId());
                load();
                mainScreen.showToast("Created portfolio \"" + name + "\"");
            } catch (Exception ex) { UiKit.error("Couldn't create portfolio", ex); }
        }));
        Button rename = UiKit.button("Rename", "ghost");
        rename.disableProperty().bind(portfolioMenu.valueProperty().isNull());
        rename.setOnAction(e -> {
            Portfolio portfolio = portfolioMenu.getValue();
            UiKit.prompt("Rename portfolio", "Name:", portfolio.name()).ifPresent(name -> {
                if (UiKit.tryAction("Couldn't rename", () -> stockDao.renamePortfolio(portfolio.portfolioId(), name))) {
                    portfolioMenu.reload(portfolio.portfolioId());
                    mainScreen.showToast("Renamed \"" + portfolio.name() + "\" to \"" + name + "\"");
                }
            });
        });
        Button delete = UiKit.button("Delete", "ghost-danger");
        delete.disableProperty().bind(portfolioMenu.valueProperty().isNull());
        delete.setOnAction(e -> {
            Portfolio portfolio = portfolioMenu.getValue();
            if (UiKit.confirm("Delete \"" + portfolio.name() + "\"?",
                    "This also deletes its trades and sector targets. This can't be undone.")
                    && UiKit.tryAction("Couldn't delete", () -> stockDao.deletePortfolio(portfolio.portfolioId()))) {
                mainScreen.setActivePortfolioId(null);
                portfolioMenu.reload(null);
                load();
                mainScreen.showToast("Deleted portfolio \"" + portfolio.name() + "\"");
            }
        });

        HBox header = UiKit.row(10, portfolioMenu, UiKit.spacer(), add, rename, delete);
        VBox page = UiKit.page("Portfolio", header, body);
        setContent(page);
        buildTable();
        load();
    }

    private void load() {
        body.getChildren().clear();
        Portfolio portfolio = portfolioMenu.getValue();
        if (portfolio == null) {
            Button create = UiKit.button("Create a portfolio", "primary");
            create.setOnAction(e -> UiKit.prompt("New portfolio", "Name:", "My Portfolio").ifPresent(name -> {
                if (UiKit.tryAction("Couldn't create portfolio", () -> stockDao.createPortfolio(mainScreen.user().userId(), name))) {
                    portfolioMenu.reload(null);
                    load();
                    mainScreen.showToast("Created portfolio \"" + name + "\"");
                }
            }));
            body.getChildren().add(UiKit.card(UiKit.label("You don't have a portfolio yet", "section-title"),
                    UiKit.label("Create one, then buy stocks from the Stocks screen.", "muted"), create));
            return;
        }

        List<Holding> holdings;
        try {
            holdings = stockDao.holdings(portfolio.portfolioId());
        } catch (Exception e) {
            UiKit.error("Couldn't load holdings", e);
            return;
        }

        double value = holdings.stream().mapToDouble(Holding::value).sum();
        double cost = holdings.stream().mapToDouble(Holding::cost).sum();
        double day = holdings.stream().mapToDouble(Holding::dayChange).sum();
        UiKit.colored(dayChange, day).setText(UiKit.change(day, value - day == 0 ? 0 : day / (value - day) * 100));
        UiKit.colored(totalReturn, value - cost).setText(UiKit.change(value - cost, cost == 0 ? 0 : (value - cost) / cost * 100));
        costBasis.setText(UiKit.money(cost));

        GridPane stats = new GridPane();
        stats.setHgap(28);
        stats.setVgap(12);
        stats.add(stat("Today", dayChange), 0, 0);
        stats.add(stat("Total return", totalReturn), 1, 0);
        stats.add(stat("Amount invested", costBasis), 0, 1);
        stats.add(stat("Holdings", UiKit.label(String.valueOf(holdings.size()), "stat-value")), 1, 1);

        loadChart();
        table.getItems().setAll(holdings);
        table.setPrefHeight(Math.max(140, 44 + holdings.size() * 40.0));
        buildPositions(holdings);
        buildAllocation(portfolio);

        VBox left = new VBox(22, UiKit.card(chart, stats),
                UiKit.card(UiKit.label("Positions", "section-title"), positions));
        HBox.setHgrow(left, Priority.ALWAYS);

        Button editTargets = UiKit.button("Edit targets", "link");
        editTargets.setOnAction(e -> editTargets(portfolio));
        VBox right = new VBox(22,
                UiKit.card(UiKit.row(8, UiKit.label("Sector allocation", "section-title"), UiKit.spacer(), editTargets), allocation));
        right.setMinWidth(330);
        right.setMaxWidth(360);

        body.getChildren().addAll(new HBox(24, left, right),
                UiKit.section("Holdings", holdings.isEmpty()
                        ? UiKit.empty("No holdings yet. Open a stock on the Stocks screen to buy shares.")
                        : table));
    }

    private VBox stat(String name, Label value) {
        return new VBox(2, UiKit.label(name, "muted"), value);
    }

    private void loadChart() {
        Portfolio portfolio = portfolioMenu.getValue();
        if (portfolio == null) return;
        try {
            LocalDate lastDay = stockDao.latestPriceDate();
            List<ValuePoint> points = stockDao.portfolioValueSeries(portfolio.portfolioId(), chart.range().startFrom(lastDay));
            chart.setChangeSuffix("Past " + chart.range().label);
            chart.setData(points.stream().map(ValuePoint::date).toList(), points.stream().map(ValuePoint::value).toList());
        } catch (Exception e) {
            UiKit.error("Couldn't load portfolio value", e);
        }
    }

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(textColumn("Symbol", Holding::ticker, "bold-cell"));
        table.getColumns().add(textColumn("Name", Holding::companyName, null));
        table.getColumns().add(textColumn("Sector", Holding::sectorName, "muted-cell"));
        table.getColumns().add(numberColumn("Shares", holding -> (double) holding.shares(), num -> String.format("%,.0f", num), false));
        table.getColumns().add(numberColumn("Avg cost", Holding::avgCost, UiKit::money, false));
        table.getColumns().add(numberColumn("Price", Holding::lastClose, UiKit::money, false));
        table.getColumns().add(numberColumn("Market value", Holding::value, UiKit::money, false));
        table.getColumns().add(numberColumn("Today", Holding::dayChange, UiKit::signedMoney, true));
        table.getColumns().add(numberColumn("Total gain", Holding::gain, UiKit::signedMoney, true));
        table.getColumns().add(numberColumn("Gain %", Holding::gainPct, UiKit::pct, true));
        table.setRowFactory(tableView -> {
            TableRow<Holding> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) mainScreen.openStockPage(row.getItem().ticker());
            });
            return row;
        });
        table.setPlaceholder(UiKit.empty("No holdings"));
    }

    static <T> TableColumn<T, String> textColumn(String title, Function<T, String> getter, String cellClass) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
        if (cellClass != null) column.getStyleClass().add(cellClass);
        return column;
    }

    static <T> TableColumn<T, Double> numberColumn(String title, Function<T, Double> getter, Function<Double, String> formatter, boolean colored) {
        TableColumn<T, Double> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getter.apply(cell.getValue())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Double num, boolean empty) {
                super.updateItem(num, empty);
                getStyleClass().removeAll("up", "down");
                if (empty || num == null) { setText(null); return; }
                setText(formatter.apply(num));
                if (colored) getStyleClass().add(num >= 0 ? "up" : "down");
            }
        });
        column.getStyleClass().add("num-column");
        return column;
    }

    private void buildPositions(List<Holding> holdings) {
        positions.getChildren().clear();
        if (holdings.isEmpty()) { positions.getChildren().add(UiKit.empty("Nothing here yet.")); return; }
        for (Holding holding : holdings) {
            Label tickerLbl = UiKit.label(holding.ticker(), "bold");
            Label sharesLbl = UiKit.label(holding.shares() + " shares", "muted");
            Label price = UiKit.label(UiKit.money(holding.lastClose()), "bold");
            double pct = holding.prevClose() == 0 ? 0 : (holding.lastClose() - holding.prevClose()) / holding.prevClose() * 100;
            Label changePill = UiKit.colored(UiKit.label(UiKit.pct(pct), "pill"), pct);
            VBox leftCol = new VBox(1, tickerLbl, sharesLbl);
            VBox rightCol = new VBox(3, price, changePill);
            rightCol.setAlignment(Pos.CENTER_RIGHT);
            HBox row = UiKit.row(8, leftCol, UiKit.spacer(), rightCol);
            row.getStyleClass().add("position-row");
            row.setPadding(new Insets(8, 6, 8, 6));
            row.setOnMouseClicked(e -> mainScreen.openStockPage(holding.ticker()));
            positions.getChildren().add(row);
        }
    }

    private void buildAllocation(Portfolio portfolio) {
        allocation.getChildren().clear();
        try {
            List<SectorTarget> rows = stockDao.sectorTargets(portfolio.portfolioId(), false);
            if (rows.isEmpty()) {
                allocation.getChildren().add(UiKit.empty("No holdings or targets yet."));
                return;
            }
            for (SectorTarget sector : rows) {
                Label name = UiKit.label(sector.sectorName(), "bold");
                Label actual = UiKit.label(String.format("%.1f%%", sector.actualPercent()), "bold");
                String targetText = sector.targetPercent() == null ? "No target set" : String.format("Target %.0f%%", sector.targetPercent());
                Label target = UiKit.label(targetText, "muted");
                ProgressBar bar = new ProgressBar(sector.actualPercent() / 100);
                bar.setMaxWidth(Double.MAX_VALUE);
                bar.getStyleClass().add("alloc-bar");
                if (sector.targetPercent() != null && Math.abs(sector.actualPercent() - sector.targetPercent()) > 5) {
                    bar.getStyleClass().add("off-target");
                    target.setText(targetText + String.format("  (%+.1f pts)", sector.actualPercent() - sector.targetPercent()));
                }
                allocation.getChildren().add(new VBox(4, UiKit.row(8, name, UiKit.spacer(), actual), bar, target));
            }
            allocation.getChildren().add(UiKit.label("Orange bars are more than 5 points away from target.", "fine-print"));
        } catch (Exception e) {
            allocation.getChildren().add(UiKit.empty(StockDao.friendly(e)));
        }
    }

    private void editTargets(Portfolio portfolio) {
        List<SectorTarget> allSectors;
        try { allSectors = stockDao.sectorTargets(portfolio.portfolioId(), true); }
        catch (Exception e) { UiKit.error("Couldn't load sectors", e); return; }

        Dialog<ButtonType> dialog = new Dialog<>();
        UiKit.style(dialog);
        dialog.setTitle("Sector targets");
        dialog.setHeaderText("Sector targets for " + portfolio.name());
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(8);
        Map<Integer, TextField> fields = new HashMap<>();
        Label total = UiKit.label("", "bold");
        Runnable updateTotal = () -> {
            double sum = 0;
            int badCount = 0;
            for (TextField field : fields.values()) {
                double pct = parse(field.getText());
                field.getStyleClass().remove("invalid");
                if (Double.isNaN(pct)) { field.getStyleClass().add("invalid"); badCount++; }
                else sum += pct;
            }
            total.getStyleClass().removeAll("down");
            if (badCount > 0) {
                total.setText("Each target must be a number from 0 to 100 (or left blank).");
            } else if (sum > 100) {
                total.setText(String.format("Total: %.1f%%. Targets can add up to at most 100%%.", sum));
            } else {
                total.setText(String.format("Total: %.1f%% of 100%%", sum));
            }
            if (badCount > 0 || sum > 100) total.getStyleClass().add("down");
            dialog.getDialogPane().lookupButton(ButtonType.OK).setDisable(badCount > 0 || sum > 100);
        };
        grid.add(UiKit.label("Sector", "muted"), 0, 0);
        grid.add(UiKit.label("Actual", "muted"), 1, 0);
        grid.add(UiKit.label("Target %", "muted"), 2, 0);
        int rowNum = 1;
        for (SectorTarget sector : allSectors) {
            TextField field = new TextField(sector.targetPercent() == null ? "" : String.format("%.0f", sector.targetPercent()));
            field.setPrefColumnCount(5);
            field.textProperty().addListener((obs, oldText, newText) -> updateTotal.run());
            fields.put(sector.sectorId(), field);
            grid.add(new Label(sector.sectorName()), 0, rowNum);
            grid.add(UiKit.label(String.format("%.1f%%", sector.actualPercent()), "muted"), 1, rowNum);
            grid.add(field, 2, rowNum);
            rowNum++;
        }
        grid.add(total, 0, rowNum, 3, 1);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        updateTotal.run();
        dialog.showAndWait().filter(choice -> choice == ButtonType.OK).ifPresent(choice -> {
            Map<Integer, Double> values = new HashMap<>();
            fields.forEach((sectorId, field) -> values.put(sectorId, parse(field.getText())));
            if (UiKit.tryAction("Couldn't save targets", () -> stockDao.saveSectorTargets(portfolio.portfolioId(), values))) {
                load();
                mainScreen.showToast("Saved sector targets for \"" + portfolio.name() + "\"");
            }
        });
    }

    private static double parse(String input) {
        if (input == null || input.isBlank()) return 0;
        try {
            double pct = Double.parseDouble(input.trim());
            return pct >= 0 && pct <= 100 ? pct : Double.NaN;
        } catch (NumberFormatException e) { return Double.NaN; }
    }
}
