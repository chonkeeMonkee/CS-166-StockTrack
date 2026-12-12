package stocktrack.ui;

import javafx.scene.control.*;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.util.List;

public final class TradesScreen extends VBox {
    private final MainScreen mainScreen;
    private final StockDao stockDao;
    private final TableView<Trade> table = new TableView<>();
    private final Label summary = UiKit.label("", "muted");
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final TextField tickerFilter = new TextField();
    private final PortfolioDropdown portfolioMenu;
    private List<Trade> allTrades = List.of();

    public TradesScreen(MainScreen mainScreen) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();
        portfolioMenu = new PortfolioDropdown(mainScreen, portfolio -> load());

        typeFilter.getItems().setAll("All trades", "Buys", "Sells");
        typeFilter.setValue("All trades");
        typeFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilter());
        tickerFilter.setPromptText("Filter by ticker");
        tickerFilter.textProperty().addListener((obs, oldVal, newVal) -> applyFilter());

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Date", trade -> trade.tradeDate().format(UiKit.DATE), null));
        TableColumn<Trade, String> type = DashboardScreen.textColumn("Type", trade -> trade.tradeType().equals("buy") ? "Buy" : "Sell", null);
        type.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                getStyleClass().removeAll("up", "down");
                setText(empty ? null : v);
                if (!empty && v != null) getStyleClass().add(v.equals("Buy") ? "up" : "down");
            }
        });
        table.getColumns().add(type);
        table.getColumns().add(DashboardScreen.textColumn("Symbol", Trade::ticker, "bold-cell"));
        table.getColumns().add(DashboardScreen.numberColumn("Shares", trade -> (double) trade.shares(), v -> String.format("%,.0f", v), false));
        table.getColumns().add(DashboardScreen.numberColumn("Price", Trade::pricePerShare, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Total", Trade::total, UiKit::money, false));
        table.getColumns().add(DashboardScreen.textColumn("Trade ID", trade -> "#" + trade.tradeId(), "muted-cell"));
        table.setPlaceholder(UiKit.empty("No trades in this portfolio yet."));
        table.setRowFactory(tableView -> {
            TableRow<Trade> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) mainScreen.openStockPage(row.getItem().ticker());
            });
            return row;
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        Button deleteBtn = UiKit.button("Delete selected trade", "ghost-danger");
        deleteBtn.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        deleteBtn.setOnAction(e -> {
            Trade trade = table.getSelectionModel().getSelectedItem();
            if (UiKit.confirm("Delete trade #" + trade.tradeId() + "?",
                    "If later sells depend on this trade, the delete will be refused.")
                    && UiKit.tryAction("Couldn't delete trade", () -> stockDao.deleteTrade(trade.tradeId()))) {
                load();
                mainScreen.showToast("Deleted trade #" + trade.tradeId() + " (" + trade.tradeType() + " " + trade.shares() + " " + trade.ticker() + ")");
            }
        });
        Button trade = UiKit.button("New trade", "primary");
        trade.setOnAction(e -> mainScreen.openPage("Stocks"));

        VBox page = UiKit.page("Trades",
                UiKit.row(10, portfolioMenu, typeFilter, tickerFilter, UiKit.spacer(), deleteBtn, trade),
                summary, table);
        VBox.setVgrow(page, Priority.ALWAYS);
        getChildren().add(page);
        load();
    }

    private void load() {
        Portfolio portfolio = portfolioMenu.getValue();
        if (portfolio == null) { allTrades = List.of(); applyFilter(); return; }
        try {
            allTrades = stockDao.trades(portfolio.portfolioId());
            applyFilter();
        } catch (Exception e) {
            UiKit.error("Couldn't load trades", e);
        }
    }

    private void applyFilter() {
        String type = typeFilter.getValue();
        String tickerText = tickerFilter.getText() == null ? "" : tickerFilter.getText().trim().toUpperCase();
        List<Trade> shown = allTrades.stream()
                .filter(trade -> type.equals("All trades") || (type.equals("Buys") == trade.tradeType().equals("buy")))
                .filter(trade -> tickerText.isEmpty() || trade.ticker().contains(tickerText))
                .toList();
        table.getItems().setAll(shown);
        double bought = shown.stream().filter(trade -> trade.tradeType().equals("buy")).mapToDouble(Trade::total).sum();
        double sold = shown.stream().filter(trade -> trade.tradeType().equals("sell")).mapToDouble(Trade::total).sum();
        summary.setText(String.format("%d trades  ·  %s bought  ·  %s sold", shown.size(),
                UiKit.money(bought), UiKit.money(sold)));
    }
}
