package stocktrack.ui;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class PriceGraph extends VBox {
    public enum Range {
        W1("1W", Period.ofWeeks(1)), M1("1M", Period.ofMonths(1)), M3("3M", Period.ofMonths(3)),
        M6("6M", Period.ofMonths(6)), Y1("1Y", Period.ofYears(1));
        final String label; final Period period;
        Range(String label, Period period) { this.label = label; this.period = period; }
        public LocalDate startFrom(LocalDate end) { return end.minus(period); }
    }

    private final Label valueLabel = UiKit.label("", "big-value");
    private final Label changeLabel = UiKit.label("", "change");
    private final Label hoverLabel = UiKit.label("", "muted");
    private final NumberAxis xAxis = new NumberAxis();
    private final NumberAxis yAxis = new NumberAxis();
    private final LineChart<Number, Number> chart = new LineChart<>(xAxis, yAxis);
    private final ToggleGroup rangeGroup = new ToggleGroup();
    private final List<LocalDate> dates = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();
    private String changeSuffix = "";
    private Range range = Range.M3;

    public PriceGraph(Consumer<Range> onRangeChange) {
        getStyleClass().add("price-chart-box");
        setSpacing(6);

        chart.getStyleClass().add("price-chart");
        chart.setLegendVisible(false);
        chart.setCreateSymbols(false);
        chart.setAnimated(false);
        chart.setHorizontalGridLinesVisible(false);
        chart.setVerticalGridLinesVisible(false);
        chart.setAlternativeRowFillVisible(false);
        chart.setPrefHeight(300);
        chart.setMinHeight(240);
        xAxis.setAutoRanging(false);
        xAxis.setTickLabelsVisible(true);
        xAxis.setMinorTickVisible(false);
        xAxis.setTickMarkVisible(false);
        xAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number num) {
                int idx = num.intValue();
                return idx >= 0 && idx < dates.size() ? dates.get(idx).format(java.time.format.DateTimeFormatter.ofPattern("MMM d")) : "";
            }
            @Override public Number fromString(String s) { return 0; }
        });
        yAxis.setForceZeroInRange(false);
        yAxis.setMinorTickVisible(false);
        yAxis.setTickMarkVisible(false);
        yAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number num) { return UiKit.money(num.doubleValue()); }
            @Override public Number fromString(String s) { return 0; }
        });

        HBox ranges = new HBox(6);
        ranges.setAlignment(Pos.CENTER_LEFT);
        for (Range option : Range.values()) {
            ToggleButton btn = new ToggleButton(option.label);
            btn.getStyleClass().add("range-button");
            btn.setToggleGroup(rangeGroup);
            btn.setUserData(option);
            if (option == range) btn.setSelected(true);
            ranges.getChildren().add(btn);
        }
        rangeGroup.selectedToggleProperty().addListener((obs, prevToggle, newToggle) -> {
            if (newToggle == null) { prevToggle.setSelected(true); return; }
            range = (Range) newToggle.getUserData();
            onRangeChange.accept(range);
        });

        getChildren().addAll(valueLabel, UiKit.row(10, changeLabel, hoverLabel), chart, ranges);
        installHover();
    }

    public Range range() { return range; }

    public void setChangeSuffix(String s) { changeSuffix = s; }

    public void setData(List<LocalDate> dateList, List<Double> valueList) {
        dates.clear(); dates.addAll(dateList);
        values.clear(); values.addAll(valueList);
        XYChart.Series<Number, Number> s = new XYChart.Series<>();
        for (int idx = 0; idx < valueList.size(); idx++) s.getData().add(new XYChart.Data<>(idx, valueList.get(idx)));
        chart.getData().setAll(List.of(s));
        xAxis.setLowerBound(0);
        xAxis.setUpperBound(Math.max(1, valueList.size() - 1));
        xAxis.setTickUnit(Math.max(1, valueList.size() / 5.0));
        boolean rising = valueList.isEmpty() || valueList.get(valueList.size() - 1) >= valueList.get(0);
        chart.getStyleClass().removeAll("up", "down");
        chart.getStyleClass().add(rising ? "up" : "down");
        showLatest();
    }

    private void showLatest() {
        if (values.isEmpty()) {
            valueLabel.setText("—");
            changeLabel.setText("No price data in this range");
            hoverLabel.setText("");
            return;
        }
        show(values.size() - 1);
        hoverLabel.setText(changeSuffix);
    }

    private void show(int idx) {
        double first = values.get(0), current = values.get(idx);
        valueLabel.setText(UiKit.money(current));
        changeLabel.setText(UiKit.change(current - first, first == 0 ? 0 : (current - first) / first * 100));
        UiKit.colored(changeLabel, current - first);
        hoverLabel.setText(dates.get(idx).format(UiKit.DATE));
    }

    private void installHover() {
        chart.setOnMouseMoved(e -> {
            if (values.isEmpty()) return;
            Node plot = chart.lookup(".chart-plot-background");
            if (plot == null) return;
            Point2D inAxis = xAxis.sceneToLocal(e.getSceneX(), e.getSceneY());
            Point2D inPlot = plot.sceneToLocal(e.getSceneX(), e.getSceneY());
            if (!plot.contains(inPlot)) { showLatest(); return; }
            int idx = (int) Math.round(xAxis.getValueForDisplay(inAxis.getX()).doubleValue());
            show(Math.max(0, Math.min(values.size() - 1, idx)));
        });
        chart.setOnMouseExited(e -> showLatest());
    }
}
