package stocktrack.ui;

import javafx.scene.control.ComboBox;
import stocktrack.model.Entities.Portfolio;

import java.util.List;
import java.util.function.Consumer;

public final class PortfolioDropdown extends ComboBox<Portfolio> {
    private final MainScreen mainScreen;
    private boolean isLoading;

    public PortfolioDropdown(MainScreen mainScreen, Consumer<Portfolio> onChange) {
        this.mainScreen = mainScreen;
        getStyleClass().add("portfolio-picker");
        setPromptText("No portfolios yet");
        valueProperty().addListener((obs, oldValue, portfolio) -> {
            if (isLoading) return;
            mainScreen.setActivePortfolioId(portfolio == null ? null : portfolio.portfolioId());
            onChange.accept(portfolio);
        });
        reload(null);
    }

    public void reload(Integer selectedId) {
        isLoading = true;
        try {
            List<Portfolio> portfolios = mainScreen.stockDao().portfolios(mainScreen.user().userId());
            getItems().setAll(portfolios);
            Integer wantedId = selectedId != null ? selectedId : mainScreen.activePortfolioId();
            Portfolio chosen = portfolios.stream().filter(portfolio -> wantedId != null && portfolio.portfolioId() == wantedId)
                    .findFirst().orElse(portfolios.isEmpty() ? null : portfolios.get(0));
            setValue(chosen);
            mainScreen.setActivePortfolioId(chosen == null ? null : chosen.portfolioId());
        } catch (Exception e) {
            UiKit.error("Couldn't load portfolios", e);
        } finally {
            isLoading = false;
        }
    }
}
