package stocktrack.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import stocktrack.StockTrackApp;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.User;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class MainScreen extends BorderPane {
    private final StockDao stockDao;
    private final User user;
    private final Map<String, Button> menuButtons = new LinkedHashMap<>();
    private Integer activePortfolioId;

    private final StackPane pageArea = new StackPane();
    private final Label toast = UiKit.label("", "status-toast");
    private SequentialTransition toastAnimation;

    public MainScreen(StockTrackApp app, StockDao stockDao, User user) {
        this.stockDao = stockDao;
        this.user = user;
        getStyleClass().add("app-root");

        toast.setMouseTransparent(true);
        toast.setVisible(false);
        toast.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 26, 0));
        pageArea.getChildren().add(toast);
        setCenter(pageArea);

        VBox sidebar = new VBox(4);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPadding(new Insets(24, 14, 20, 14));
        Label logo = UiKit.label("StockTrack", "logo");
        logo.setPadding(new Insets(0, 0, 22, 10));
        sidebar.getChildren().add(logo);

        addMenuButton(sidebar, "Portfolio", () -> new DashboardScreen(this));
        addMenuButton(sidebar, "Stocks", () -> new StocksScreen(this, null));
        addMenuButton(sidebar, "Trades", () -> new TradesScreen(this));
        addMenuButton(sidebar, "Watchlists", () -> new WatchlistsScreen(this));
        addMenuButton(sidebar, "Reports", () -> new ReportsScreen(this));
        if (user.isAdmin()) addMenuButton(sidebar, "Admin", () -> new AdminScreen(this));

        Region filler = new Region();
        VBox.setVgrow(filler, Priority.ALWAYS);
        Label nameLabel = UiKit.label(user.username(), "user-name");
        Label roleLabel = UiKit.label(user.isAdmin() ? "Administrator" : "Investor", "muted");
        Button logout = UiKit.button("Log out", "link");
        logout.setOnAction(click -> app.openLoginPage());
        VBox account = new VBox(2, nameLabel, roleLabel, logout);
        account.setPadding(new Insets(0, 0, 0, 10));
        sidebar.getChildren().addAll(filler, account);

        setLeft(sidebar);
        openPage("Portfolio");
    }

    private void addMenuButton(VBox sidebar, String name, Supplier<Node> screen) {
        Button btn = UiKit.button(name, "nav-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setUserData(screen);
        btn.setOnAction(click -> openPage(name));
        menuButtons.put(name, btn);
        sidebar.getChildren().add(btn);
    }

    @SuppressWarnings("unchecked")
    public void openPage(String name) {
        menuButtons.forEach((key, btn) -> btn.getStyleClass().remove("active"));
        Button btn = menuButtons.get(name);
        btn.getStyleClass().add("active");
        swapPage(((Supplier<Node>) btn.getUserData()).get());
    }

    public void openStockPage(String ticker) {
        menuButtons.forEach((key, btn) -> btn.getStyleClass().remove("active"));
        menuButtons.get("Stocks").getStyleClass().add("active");
        swapPage(new StocksScreen(this, ticker));
    }

    private void swapPage(Node screen) {
        pageArea.getChildren().setAll(screen, toast);
    }

    public void showToast(String message) {
        if (toastAnimation != null) toastAnimation.stop();
        toast.setText("✓  " + message);
        toast.setOpacity(0);
        toast.setVisible(true);
        FadeTransition fadeIn = new FadeTransition(Duration.millis(160), toast);
        fadeIn.setToValue(1);
        PauseTransition pause = new PauseTransition(Duration.seconds(3.2));
        FadeTransition fadeOut = new FadeTransition(Duration.millis(450), toast);
        fadeOut.setToValue(0);
        toastAnimation = new SequentialTransition(fadeIn, pause, fadeOut);
        toastAnimation.setOnFinished(done -> toast.setVisible(false));
        toastAnimation.play();
    }

    public StockDao stockDao() { return stockDao; }
    public User user() { return user; }
    public Integer activePortfolioId() { return activePortfolioId; }
    public void setActivePortfolioId(Integer id) { activePortfolioId = id; }
}
