package stocktrack.ui;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.util.List;

public final class WatchlistsScreen extends HBox {
    private final MainScreen mainScreen;
    private final StockDao stockDao;
    private final ListView<Watchlist> lists = new ListView<>();
    private final TableView<WatchlistItem> items = new TableView<>();
    private final ComboBox<Company> addBox = new ComboBox<>();
    private final Label title = UiKit.label("", "page-title");
    private final Label subtitle = UiKit.label("", "muted");

    public WatchlistsScreen(MainScreen mainScreen) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();

        lists.getStyleClass().add("company-list");
        lists.setCellFactory(listView -> new ListCell<>() {
            @Override protected void updateItem(Watchlist watchlist, boolean empty) {
                super.updateItem(watchlist, empty);
                if (empty || watchlist == null) { setGraphic(null); setText(null); return; }
                setGraphic(new VBox(1, UiKit.label(watchlist.name(), "bold"),
                        UiKit.label(watchlist.itemCount() + " compan" + (watchlist.itemCount() == 1 ? "y" : "ies"), "muted")));
            }
        });
        lists.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, watchlist) -> showItems(watchlist));
        VBox.setVgrow(lists, Priority.ALWAYS);

        Button create = UiKit.button("New watchlist", "primary", "wide");
        create.setOnAction(e -> UiKit.prompt("New watchlist", "Name:", "").ifPresent(name -> {
            if (UiKit.tryAction("Couldn't create watchlist", () -> stockDao.createWatchlist(mainScreen.user().userId(), name))) {
                loadLists(name);
                mainScreen.showToast("Created watchlist \"" + name + "\"");
            }
        }));
        VBox left = new VBox(12, UiKit.label("Watchlists", "page-title"), lists, create);
        left.setPadding(new Insets(28, 16, 20, 24));
        left.setMinWidth(270);
        left.setMaxWidth(270);
        left.getStyleClass().add("list-pane");

        items.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        items.getColumns().add(DashboardScreen.textColumn("Symbol", WatchlistItem::ticker, "bold-cell"));
        items.getColumns().add(DashboardScreen.textColumn("Name", WatchlistItem::companyName, null));
        items.getColumns().add(DashboardScreen.numberColumn("Price", WatchlistItem::lastClose, UiKit::money, false));
        items.getColumns().add(DashboardScreen.numberColumn("Today", WatchlistItem::changePct, UiKit::pct, true));
        items.getColumns().add(DashboardScreen.textColumn("Added", item -> item.dateAdded().format(UiKit.DATE), "muted-cell"));
        items.setPlaceholder(UiKit.empty("No companies on this watchlist yet. Add one above."));
        items.setRowFactory(tableView -> {
            TableRow<WatchlistItem> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) mainScreen.openStockPage(row.getItem().ticker());
            });
            return row;
        });
        VBox.setVgrow(items, Priority.ALWAYS);

        try { addBox.getItems().setAll(stockDao.searchCompanies("")); } catch (Exception ignored) { }
        addBox.setPromptText("Add a company");
        addBox.setPrefWidth(280);
        var noList = lists.getSelectionModel().selectedItemProperty().isNull();
        addBox.disableProperty().bind(noList);
        Button add = UiKit.button("Add", "secondary");
        add.disableProperty().bind(noList.or(addBox.valueProperty().isNull()));
        add.setOnAction(e -> {
            Watchlist watchlist = lists.getSelectionModel().getSelectedItem();
            Company company = addBox.getValue();
            if (UiKit.tryAction("Couldn't add", () -> stockDao.addToWatchlist(watchlist.watchlistId(), company.ticker()))) {
                addBox.setValue(null);
                loadLists(watchlist.name());
                mainScreen.showToast("Added " + company.ticker() + " to \"" + watchlist.name() + "\"");
            }
        });
        Button remove = UiKit.button("Remove selected", "ghost-danger");
        remove.disableProperty().bind(items.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(e -> {
            WatchlistItem item = items.getSelectionModel().getSelectedItem();
            Watchlist watchlist = lists.getSelectionModel().getSelectedItem();
            if (UiKit.tryAction("Couldn't remove", () -> stockDao.removeFromWatchlist(item.watchlistId(), item.ticker()))) {
                loadLists(watchlist.name());
                mainScreen.showToast("Removed " + item.ticker() + " from \"" + watchlist.name() + "\"");
            }
        });
        Button rename = UiKit.button("Rename", "ghost");
        rename.disableProperty().bind(noList);
        rename.setOnAction(e -> {
            Watchlist watchlist = lists.getSelectionModel().getSelectedItem();
            UiKit.prompt("Rename watchlist", "Name:", watchlist.name()).ifPresent(name -> {
                if (UiKit.tryAction("Couldn't rename", () -> stockDao.renameWatchlist(watchlist.watchlistId(), name))) {
                    loadLists(name);
                    mainScreen.showToast("Renamed \"" + watchlist.name() + "\" to \"" + name + "\"");
                }
            });
        });
        Button delete = UiKit.button("Delete watchlist", "ghost-danger");
        delete.disableProperty().bind(noList);
        delete.setOnAction(e -> {
            Watchlist watchlist = lists.getSelectionModel().getSelectedItem();
            if (UiKit.confirm("Delete \"" + watchlist.name() + "\"?", "The companies stay in the database; only this list is removed.")
                    && UiKit.tryAction("Couldn't delete", () -> stockDao.deleteWatchlist(watchlist.watchlistId()))) {
                loadLists(null);
                mainScreen.showToast("Deleted watchlist \"" + watchlist.name() + "\"");
            }
        });

        VBox right = new VBox(16,
                UiKit.row(10, new VBox(2, title, subtitle), UiKit.spacer(), rename, delete),
                UiKit.row(10, addBox, add, UiKit.spacer(), remove),
                items,
                UiKit.label("Double-click a row to open the stock.", "fine-print"));
        right.setPadding(new Insets(28, 36, 30, 28));
        HBox.setHgrow(right, Priority.ALWAYS);
        getChildren().addAll(left, right);
        loadLists(null);
    }

    private void loadLists(String nameToSelect) {
        try {
            List<Watchlist> allLists = stockDao.watchlists(mainScreen.user().userId());
            lists.getItems().setAll(allLists);
            Watchlist toSelect = allLists.stream().filter(watchlist -> watchlist.name().equals(nameToSelect)).findFirst()
                    .orElse(allLists.isEmpty() ? null : allLists.get(0));
            if (toSelect != null) lists.getSelectionModel().select(toSelect);
            else showItems(null);
        } catch (Exception e) {
            UiKit.error("Couldn't load watchlists", e);
        }
    }

    private void showItems(Watchlist watchlist) {
        if (watchlist == null) {
            title.setText("No watchlist selected");
            subtitle.setText("Create a watchlist to track companies you're interested in.");
            items.getItems().clear();
            return;
        }
        title.setText(watchlist.name());
        subtitle.setText("Created " + watchlist.createdDate().format(UiKit.DATE));
        try {
            items.getItems().setAll(stockDao.watchlistItems(watchlist.watchlistId()));
        } catch (Exception e) {
            UiKit.error("Couldn't load watchlist", e);
        }
    }
}
