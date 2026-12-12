package stocktrack.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import stocktrack.db.StockDao;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

public final class UiKit {
    private UiKit() { }

    private static final NumberFormat MONEY = NumberFormat.getCurrencyInstance(Locale.US);
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy");

    public static String money(double amount) { return MONEY.format(amount); }

    public static String signedMoney(double amount) { return (amount >= 0 ? "+" : "−") + MONEY.format(Math.abs(amount)); }

    public static String pct(double amount) { return String.format("%s%.2f%%", amount >= 0 ? "+" : "−", Math.abs(amount)); }

    public static String change(double amount, double percent) {
        return signedMoney(amount) + " (" + pct(percent) + ")";
    }

    public static <T extends Labeled> T colored(T label, double value) {
        label.getStyleClass().removeAll("up", "down");
        label.getStyleClass().add(value >= 0 ? "up" : "down");
        return label;
    }

    public static Label label(String text, String... styleClasses) {
        Label lbl = new Label(text);
        lbl.getStyleClass().addAll(styleClasses);
        return lbl;
    }

    public static VBox card(Node... children) {
        for (Node node : children) {
            if (node instanceof Label lbl && lbl.getStyleClass().contains("muted")) lbl.setWrapText(true);
        }
        VBox box = new VBox(12, children);
        box.getStyleClass().add("card");
        box.setPadding(new Insets(18));
        return box;
    }

    public static VBox section(String title, Node... children) {
        VBox box = new VBox(10);
        box.getChildren().add(label(title, "section-title"));
        box.getChildren().addAll(children);
        return box;
    }

    public static Region spacer() {
        Region filler = new Region();
        HBox.setHgrow(filler, Priority.ALWAYS);
        return filler;
    }

    public static Button button(String text, String... styleClasses) {
        Button btn = new Button(text);
        btn.getStyleClass().addAll(styleClasses);
        return btn;
    }

    public static ScrollPane scroll(Node content) {
        ScrollPane pane = new ScrollPane(content);
        pane.setFitToWidth(true);
        pane.getStyleClass().add("page-scroll");
        return pane;
    }

    public static VBox page(String title, Node... children) {
        VBox box = new VBox(22);
        box.setPadding(new Insets(28, 36, 36, 36));
        box.getChildren().add(label(title, "page-title"));
        box.getChildren().addAll(children);
        return box;
    }

    public static Label empty(String text) {
        Label lbl = label(text, "muted");
        lbl.setWrapText(true);
        lbl.setPadding(new Insets(10, 0, 10, 0));
        return lbl;
    }

    public static void error(String title, Exception e) {
        error(title, StockDao.friendly(e));
    }

    public static void error(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        style(alert);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void info(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        style(alert);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        style(alert);
        alert.setTitle(title);
        alert.setHeaderText(title);
        return alert.showAndWait().filter(btn -> btn == ButtonType.OK).isPresent();
    }

    public static Optional<String> prompt(String title, String label, String initial) {
        TextInputDialog dialog = new TextInputDialog(initial == null ? "" : initial);
        style(dialog);
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.setContentText(label);
        return dialog.showAndWait().map(String::trim).filter(input -> !input.isEmpty());
    }

    public static void style(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().add(UiKit.class.getResource("/stocktrack/styles.css").toExternalForm());
        dialog.getDialogPane().getStyleClass().add("st-dialog");
    }

    public static boolean tryAction(String title, DbAction action) {
        try {
            action.run();
            return true;
        } catch (Exception e) {
            error(title, e);
            return false;
        }
    }

    @FunctionalInterface public interface DbAction { void run() throws Exception; }

    public static HBox row(double spacing, Node... nodes) {
        HBox rowBox = new HBox(spacing, nodes);
        rowBox.setAlignment(Pos.CENTER_LEFT);
        for (Node node : nodes) {
            if (node instanceof Labeled lbl) lbl.setMinWidth(Region.USE_PREF_SIZE);
        }
        return rowBox;
    }
}
