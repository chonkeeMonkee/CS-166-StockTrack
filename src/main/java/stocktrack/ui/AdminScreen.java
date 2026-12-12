package stocktrack.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.*;

import java.io.File;
import java.time.LocalDate;
import java.util.List;

public final class AdminScreen extends VBox {
    private final MainScreen mainScreen;
    private final StockDao stockDao;

    public AdminScreen(MainScreen mainScreen) {
        this.mainScreen = mainScreen;
        this.stockDao = mainScreen.stockDao();
        TabPane tabs = new TabPane(
                tab("Companies", companiesTab()),
                tab("Sectors", sectorsTab()),
                tab("Daily prices", pricesTab()),
                tab("Users", usersTab()));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        VBox page = UiKit.page("Admin", UiKit.label("Maintain the market data every investor sees.", "muted"), tabs);
        VBox.setVgrow(page, Priority.ALWAYS);
        getChildren().add(page);
    }

    private static Tab tab(String name, Node content) {
        Tab newTab = new Tab(name, content);
        return newTab;
    }

    private static VBox form(String title, Node... fields) {
        VBox card = UiKit.card(UiKit.label(title, "section-title"));
        card.getChildren().addAll(fields);
        card.setMinWidth(300);
        card.setMaxWidth(320);
        return card;
    }

    private static VBox field(String label, Node control) {
        return new VBox(4, UiKit.label(label, "field-label"), control);
    }

    private static HBox split(Node table, Node form) {
        HBox.setHgrow(table, Priority.ALWAYS);
        HBox layout = new HBox(20, table, form);
        layout.setPadding(new Insets(18, 0, 0, 0));
        return layout;
    }

    private Node companiesTab() {
        TableView<Company> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Ticker", Company::ticker, "bold-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Name", Company::companyName, null));
        table.getColumns().add(DashboardScreen.textColumn("Exchange", Company::exchange, "muted-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Sector", Company::sectorName, null));
        table.getColumns().add(DashboardScreen.numberColumn("Last close", Company::lastClose, UiKit::money, false));
        table.getColumns().add(DashboardScreen.textColumn("Last price date",
                company -> company.lastDate() == null ? "no prices" : company.lastDate().format(UiKit.DATE), "muted-cell"));

        TextField ticker = new TextField();
        TextField name = new TextField();
        TextField exchange = new TextField();
        ComboBox<Sector> sector = new ComboBox<>();
        sector.setMaxWidth(Double.MAX_VALUE);

        Runnable reload = () -> {
            try {
                table.getItems().setAll(stockDao.searchCompanies(""));
                sector.getItems().setAll(stockDao.sectors());
            } catch (Exception e) { UiKit.error("Couldn't load companies", e); }
        };
        Runnable clear = () -> {
            table.getSelectionModel().clearSelection();
            ticker.clear(); name.clear(); exchange.clear(); sector.setValue(null);
            ticker.setDisable(false);
        };
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, company) -> {
            if (company == null) return;
            ticker.setText(company.ticker());
            ticker.setDisable(true);
            name.setText(company.companyName());
            exchange.setText(company.exchange());
            sector.getItems().stream().filter(opt -> opt.sectorId() == company.sectorId()).findFirst().ifPresent(sector::setValue);
        });

        var noneSelected = table.getSelectionModel().selectedItemProperty().isNull();
        Button add = UiKit.button("Add company", "primary", "wide");
        add.disableProperty().bind(noneSelected.not());
        add.setOnAction(e -> {
            if (ticker.getText().isBlank() || name.getText().isBlank() || exchange.getText().isBlank() || sector.getValue() == null) {
                UiKit.error("Add company", "Fill in ticker, name, exchange and sector.");
                return;
            }
            String tickerText = ticker.getText().trim().toUpperCase();
            if (UiKit.tryAction("Couldn't add company", () -> stockDao.addCompany(ticker.getText(), name.getText(),
                    exchange.getText(), sector.getValue().sectorId()))) {
                reload.run(); clear.run();
                mainScreen.showToast("Added company " + tickerText);
            }
        });
        Button save = UiKit.button("Save changes", "secondary", "wide");
        save.disableProperty().bind(noneSelected);
        save.setOnAction(e -> {
            Company company = table.getSelectionModel().getSelectedItem();
            if (name.getText().isBlank() || exchange.getText().isBlank() || sector.getValue() == null) {
                UiKit.error("Save company", "Company name, exchange and sector can't be empty.");
                return;
            }
            if (UiKit.tryAction("Couldn't save company", () -> stockDao.updateCompany(company.ticker(), name.getText(),
                    exchange.getText(), sector.getValue().sectorId()))) {
                reload.run(); clear.run();
                mainScreen.showToast("Saved changes to " + company.ticker());
            }
        });
        Button delete = UiKit.button("Delete company", "ghost-danger", "wide");
        delete.disableProperty().bind(noneSelected);
        delete.setOnAction(e -> {
            Company company = table.getSelectionModel().getSelectedItem();
            if (UiKit.confirm("Delete " + company.ticker() + "?", "Its price history and watchlist entries are deleted too. Companies that appear in trades can't be deleted.")
                    && UiKit.tryAction("Couldn't delete company", () -> stockDao.deleteCompany(company.ticker()))) {
                reload.run(); clear.run();
                mainScreen.showToast("Deleted company " + company.ticker());
            }
        });
        Button clearBtn = UiKit.button("Clear form", "link");
        clearBtn.setOnAction(e -> clear.run());

        reload.run();
        return split(table, form("Company",
                field("Ticker", ticker), field("Company name", name), field("Exchange", exchange),
                field("Sector", sector), add, save, delete, clearBtn,
                UiKit.label("Tickers can't be changed after a company is created. To add a new company, "
                        + "click Clear form first.", "fine-print")));
    }

    private Node sectorsTab() {
        TableView<Sector> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Sector", Sector::sectorName, "bold-cell"));
        table.getColumns().add(DashboardScreen.numberColumn("Companies", sector -> (double) sector.companyCount(), num -> String.format("%.0f", num), false));
        TextField name = new TextField();
        Runnable reload = () -> {
            try { table.getItems().setAll(stockDao.sectors()); } catch (Exception e) { UiKit.error("Couldn't load sectors", e); }
        };
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, sector) -> { if (sector != null) name.setText(sector.sectorName()); });

        BooleanBinding nameBlank = Bindings.createBooleanBinding(() -> name.getText().isBlank(), name.textProperty());
        var noneSelected = table.getSelectionModel().selectedItemProperty().isNull();

        Button add = UiKit.button("Add sector", "primary", "wide");
        add.disableProperty().bind(nameBlank);
        add.setOnAction(e -> {
            String newName = name.getText().trim();
            if (UiKit.tryAction("Couldn't add sector", () -> stockDao.addSector(newName))) {
                reload.run(); name.clear();
                mainScreen.showToast("Added sector \"" + newName + "\"");
            }
        });
        Button rename = UiKit.button("Rename selected", "secondary", "wide");
        rename.disableProperty().bind(noneSelected.or(nameBlank));
        rename.setOnAction(e -> {
            Sector sector = table.getSelectionModel().getSelectedItem();
            String newName = name.getText().trim();
            if (UiKit.tryAction("Couldn't rename sector", () -> stockDao.renameSector(sector.sectorId(), newName))) {
                reload.run();
                mainScreen.showToast("Renamed sector \"" + sector.sectorName() + "\" to \"" + newName + "\"");
            }
        });
        Button delete = UiKit.button("Delete selected", "ghost-danger", "wide");
        delete.disableProperty().bind(noneSelected);
        delete.setOnAction(e -> {
            Sector sector = table.getSelectionModel().getSelectedItem();
            if (UiKit.confirm("Delete " + sector.sectorName() + "?", "Sectors that still have companies or portfolio targets can't be deleted.")
                    && UiKit.tryAction("Couldn't delete sector", () -> stockDao.deleteSector(sector.sectorId()))) {
                reload.run(); name.clear();
                mainScreen.showToast("Deleted sector \"" + sector.sectorName() + "\"");
            }
        });
        reload.run();
        return split(table, form("Sector", field("Sector name", name), add, rename, delete,
                UiKit.label("Renaming a sector updates it everywhere, because the name is stored only here.", "fine-print")));
    }

    private Node pricesTab() {
        ComboBox<Company> companyBox = new ComboBox<>();
        companyBox.setPromptText("Choose a company");
        companyBox.setPrefWidth(320);
        TableView<PricePoint> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Date", point -> point.date().format(UiKit.DATE), null));
        table.getColumns().add(DashboardScreen.numberColumn("Open", PricePoint::open, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("High", PricePoint::high, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Low", PricePoint::low, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Close", PricePoint::close, UiKit::money, false));
        table.getColumns().add(DashboardScreen.numberColumn("Volume", point -> (double) point.volume(), num -> String.format("%,.0f", num), false));
        table.setPlaceholder(UiKit.empty("Choose a company to see its last 60 days of prices."));

        DatePicker date = new DatePicker(LocalDate.now());
        date.setMaxWidth(Double.MAX_VALUE);
        TextField open = new TextField(), high = new TextField(), low = new TextField(), close = new TextField(), volume = new TextField();

        Runnable reload = () -> {
            Company company = companyBox.getValue();
            if (company == null) return;
            try {
                List<PricePoint> points = stockDao.priceHistory(company.ticker(), LocalDate.now().minusDays(90), LocalDate.now().plusDays(1));
                List<PricePoint> recent = new java.util.ArrayList<>(points);
                java.util.Collections.reverse(recent);
                table.getItems().setAll(recent.subList(0, Math.min(60, recent.size())));
            } catch (Exception e) { UiKit.error("Couldn't load prices", e); }
        };
        companyBox.valueProperty().addListener((obs, oldVal, company) -> reload.run());
        try { companyBox.getItems().setAll(stockDao.searchCompanies("")); } catch (Exception ignored) { }

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, point) -> {
            if (point == null) return;
            date.setValue(point.date());
            open.setText(String.valueOf(point.open())); high.setText(String.valueOf(point.high()));
            low.setText(String.valueOf(point.low())); close.setText(String.valueOf(point.close()));
            volume.setText(String.valueOf(point.volume()));
        });

        Button save = UiKit.button("Save price", "primary", "wide");
        save.setOnAction(e -> {
            Company company = companyBox.getValue();
            if (company == null || date.getValue() == null) { UiKit.error("Save price", "Choose a company and a date."); return; }
            try {
                PricePoint point = new PricePoint(company.ticker(), date.getValue(), Double.parseDouble(open.getText()),
                        Double.parseDouble(close.getText()), Double.parseDouble(high.getText()),
                        Double.parseDouble(low.getText()), Long.parseLong(volume.getText().trim()));
                if (point.volume() > Integer.MAX_VALUE) {
                    UiKit.error("Save price", String.format("Volume can be at most %,d.", Integer.MAX_VALUE));
                    return;
                }
                if (UiKit.tryAction("Couldn't save price", () -> stockDao.upsertPrice(point))) {
                    reload.run();
                    mainScreen.showToast("Saved " + company.ticker() + " price for " + point.date().format(UiKit.DATE));
                }
            } catch (NumberFormatException ex) {
                UiKit.error("Save price", "Open, high, low and close must be numbers, and volume a whole number.");
            }
        });
        Button delete = UiKit.button("Delete selected day", "ghost-danger", "wide");
        delete.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        delete.setOnAction(e -> {
            PricePoint point = table.getSelectionModel().getSelectedItem();
            if (UiKit.confirm("Delete " + point.ticker() + " on " + point.date().format(UiKit.DATE) + "?", "Trades on this date will no longer match a trading day.")
                    && UiKit.tryAction("Couldn't delete price", () -> stockDao.deletePrice(point.ticker(), point.date()))) {
                reload.run();
                mainScreen.showToast("Deleted " + point.ticker() + " price for " + point.date().format(UiKit.DATE));
            }
        });
        Button importCsv = UiKit.button("Import CSV…", "secondary");
        importCsv.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Import daily prices");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
            File file = chooser.showOpenDialog(getScene().getWindow());
            if (file == null) return;
            try {
                int imported = stockDao.importPricesCsv(file.toPath());
                reload.run();
                mainScreen.showToast("Imported " + imported + " price row" + (imported == 1 ? "" : "s") + " from " + file.getName());
            } catch (Exception ex) { UiKit.error("Import failed (nothing was loaded)", ex); }
        });

        VBox left = new VBox(12, UiKit.row(10, companyBox, UiKit.spacer(), importCsv), table,
                UiKit.label("CSV columns (same as data/pricehistory.csv): ticker,price_date,open_price,high_price,low_price,close_price,volume. Existing days are updated.", "fine-print"));
        VBox.setVgrow(table, Priority.ALWAYS);
        return split(left, form("Daily price",
                field("Date", date), field("Open", open), field("High", high), field("Low", low),
                field("Close", close), field("Volume", volume), save, delete,
                UiKit.label("The database rejects rows where low or high don't bound open and close.", "fine-print")));
    }

    private Node usersTab() {
        TableView<User> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getColumns().add(DashboardScreen.textColumn("Username", User::username, "bold-cell"));
        table.getColumns().add(DashboardScreen.textColumn("Email", User::email, null));
        table.getColumns().add(DashboardScreen.textColumn("Role", User::role, null));
        table.getColumns().add(DashboardScreen.textColumn("Joined", account -> account.joinDate().format(UiKit.DATE), "muted-cell"));
        Runnable reload = () -> {
            try { table.getItems().setAll(stockDao.users()); } catch (Exception e) { UiKit.error("Couldn't load users", e); }
        };
        Button toggle = UiKit.button("Switch role", "secondary", "wide");
        toggle.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        toggle.setOnAction(e -> {
            User account = table.getSelectionModel().getSelectedItem();
            if (account.userId() == mainScreen.user().userId()) { UiKit.error("Switch role", "You can't change your own role."); return; }
            String newRole = account.isAdmin() ? "investor" : "admin";
            if (UiKit.tryAction("Couldn't change role", () -> stockDao.setUserRole(account.userId(), newRole))) {
                reload.run();
                mainScreen.showToast(account.username() + " is now " + (newRole.equals("admin") ? "an administrator" : "an investor"));
            }
        });
        reload.run();
        return split(table, form("User role", toggle,
                UiKit.label("Administrators can edit companies, sectors and prices. Investors only see their own portfolios, trades and watchlists.", "fine-print")));
    }
}
