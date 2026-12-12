package stocktrack.model;

import java.time.LocalDate;

public final class Entities {
    private Entities() { }

    public record User(int userId, String username, String email, String role, LocalDate joinDate) {
        public boolean isAdmin() { return "admin".equals(role); }
        @Override public String toString() { return username; }
    }

    public record Sector(int sectorId, String sectorName, int companyCount) {
        @Override public String toString() { return sectorName; }
    }

    public record Company(String ticker, String companyName, String exchange, int sectorId,
                          String sectorName, double lastClose, double prevClose, LocalDate lastDate) {
        public double change() { return lastClose - prevClose; }
        public double changePct() { return prevClose == 0 ? 0 : (lastClose - prevClose) / prevClose * 100; }
        @Override public String toString() { return ticker + " — " + companyName; }
    }

    public record PricePoint(String ticker, LocalDate date, double open, double close,
                             double high, double low, long volume) { }

    public record Portfolio(int portfolioId, int userId, String name, LocalDate createdDate) {
        @Override public String toString() { return name; }
    }

    public record Trade(int tradeId, int portfolioId, String ticker, String tradeType,
                        int shares, double pricePerShare, LocalDate tradeDate) {
        public double total() { return shares * pricePerShare; }
    }

    public record Watchlist(int watchlistId, int userId, String name, LocalDate createdDate, int itemCount) {
        @Override public String toString() { return name; }
    }

    public record WatchlistItem(int watchlistId, String ticker, LocalDate dateAdded, String companyName,
                                double lastClose, double prevClose) {
        public double changePct() { return prevClose == 0 ? 0 : (lastClose - prevClose) / prevClose * 100; }
    }

    public record SectorTarget(int portfolioId, int sectorId, String sectorName,
                               Double targetPercent, double actualPercent, double actualValue) { }

    public record Holding(int portfolioId, String portfolioName, String ticker, String companyName,
                          String sectorName, long shares, double avgCost, double lastClose, double prevClose) {
        public double value() { return shares * lastClose; }
        public double cost() { return shares * avgCost; }
        public double gain() { return value() - cost(); }
        public double gainPct() { return cost() == 0 ? 0 : gain() / cost() * 100; }
        public double dayChange() { return shares * (lastClose - prevClose); }
    }

    public record ValuePoint(LocalDate date, double value) { }

    public record SectorPerformance(String sectorName, int companies, double avgChangePct) { }

    public record AllocationRow(String portfolioName, String sectorName, double actualPercent,
                                Double targetPercent) {
        public Double difference() { return targetPercent == null ? null : actualPercent - targetPercent; }
    }
}
