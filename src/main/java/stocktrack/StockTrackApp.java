package stocktrack;

import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import stocktrack.db.DbConnector;
import stocktrack.db.StockDao;
import stocktrack.model.Entities.User;
import stocktrack.ui.LoginScreen;
import stocktrack.ui.MainScreen;

public class StockTrackApp extends Application {
    private Stage stage;
    private DbConnector connector;
    private StockDao stockDao;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        this.connector = new DbConnector();
        this.stockDao = new StockDao(connector);
        stage.setTitle("StockTrack");
        stage.setMinWidth(1100);
        stage.setMinHeight(720);
        openLoginPage();
        stage.show();
    }

    public void openLoginPage() {
        swapRoot(new LoginScreen(this, connector, stockDao));
    }

    public MainScreen openMainPage(User user) {
        MainScreen home = new MainScreen(this, stockDao, user);
        swapRoot(home);
        return home;
    }

    private void swapRoot(Parent root) {
        if (stage.getScene() == null) {
            Scene scene = new Scene(root, 1320, 860);
            scene.getStylesheets().add(StockTrackApp.class.getResource("/stocktrack/styles.css").toExternalForm());
            stage.setScene(scene);
        } else {
            stage.getScene().setRoot(root);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
