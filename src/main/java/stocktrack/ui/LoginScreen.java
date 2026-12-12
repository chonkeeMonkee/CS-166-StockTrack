package stocktrack.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import stocktrack.StockTrackApp;
import stocktrack.db.DbConnector;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.User;

import java.util.List;

public final class LoginScreen extends StackPane {
    public LoginScreen(StockTrackApp app, DbConnector connector, StockDao stockDao) {
        getStyleClass().add("login-root");

        Label logo = UiKit.label("StockTrack", "logo-large");
        Label tagline = UiKit.label("Every portfolio, every trade, one place.", "muted");

        List<User> users;
        try {
            users = stockDao.users();
        } catch (Exception e) {
            Label errorTitle = UiKit.label("Can't connect to the database at " + connector.url(), "section-title");
            errorTitle.setWrapText(true);
            Label errorDetail = UiKit.label(StockDao.friendly(e) + "\n\nCheck that PostgreSQL is running, that the "
                    + "stocktrack database exists with create_db.sql and load_data.sql loaded, and that "
                    + "db.properties has the right user and password.", "muted");
            errorDetail.setWrapText(true);
            Button retry = UiKit.button("Try again", "primary");
            retry.setOnAction(click -> app.openLoginPage());
            VBox errorCard = UiKit.card(logo, errorTitle, errorDetail, retry);
            errorCard.setMaxWidth(520);
            errorCard.setMaxHeight(Region.USE_PREF_SIZE);
            getChildren().add(errorCard);
            return;
        }

        ComboBox<User> accountBox = new ComboBox<>();
        accountBox.getItems().setAll(users);
        accountBox.setMaxWidth(Double.MAX_VALUE);
        accountBox.setPromptText("Choose an account");
        accountBox.setCellFactory(listView -> new ListCell<>() {
            @Override protected void updateItem(User account, boolean empty) {
                super.updateItem(account, empty);
                setText(empty || account == null ? null : account.username() + (account.isAdmin() ? "  (administrator)" : "") + "  ·  " + account.email());
            }
        });
        if (!users.isEmpty()) accountBox.getSelectionModel().select(users.stream()
                .filter(account -> !account.isAdmin()).findFirst().orElse(users.get(0)));

        Button loginBtn = UiKit.button("Log in", "primary", "wide");
        loginBtn.setDefaultButton(true);
        loginBtn.setOnAction(click -> {
            if (accountBox.getValue() != null) app.openMainPage(accountBox.getValue());
        });

        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");
        TextField emailField = new TextField();
        emailField.setPromptText("Email");
        Button createBtn = UiKit.button("Create account", "secondary", "wide");
        createBtn.setOnAction(click -> {
            if (usernameField.getText().isBlank() || !emailField.getText().contains("@")) {
                UiKit.error("Create account", "Enter a username and a valid email address.");
                return;
            }
            try {
                User account = stockDao.createUser(usernameField.getText(), emailField.getText());
                app.openMainPage(account).showToast("Welcome, " + account.username() + "! Your account is ready.");
            } catch (Exception e) {
                UiKit.error("Couldn't create account", e);
            }
        });

        VBox form = UiKit.card(
                logo, tagline,
                UiKit.label("Log in", "section-title"), accountBox, loginBtn,
                new Separator(),
                UiKit.label("New here?", "section-title"), usernameField, emailField, createBtn);
        form.setMaxWidth(420);
        form.setMaxHeight(Region.USE_PREF_SIZE);
        form.setPadding(new Insets(32));
        form.setAlignment(Pos.CENTER_LEFT);
        getChildren().add(form);
    }
}
