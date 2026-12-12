DROP TABLE IF EXISTS SectorTarget CASCADE;
DROP TABLE IF EXISTS WatchlistItem CASCADE;
DROP TABLE IF EXISTS Trade CASCADE;
DROP TABLE IF EXISTS Watchlist CASCADE;
DROP TABLE IF EXISTS Portfolio CASCADE;
DROP TABLE IF EXISTS PriceHistory CASCADE;
DROP TABLE IF EXISTS Company CASCADE;
DROP TABLE IF EXISTS Sector CASCADE;
DROP TABLE IF EXISTS Users CASCADE;

CREATE TABLE Users(
    user_id INTEGER,
    username VARCHAR(30) NOT NULL,
    email VARCHAR(100) NOT NULL,
    role VARCHAR(10) NOT NULL,
    join_date DATE NOT NULL,
    PRIMARY KEY (user_id),
    UNIQUE (username),
    UNIQUE (email),
    CHECK (role IN ('investor', 'admin'))
);

CREATE TABLE Sector(
    sector_id INTEGER,
    sector_name VARCHAR(50) NOT NULL,
    PRIMARY KEY (sector_id),
    UNIQUE (sector_name)
);

CREATE TABLE Company(
    ticker VARCHAR(10),
    company_name VARCHAR(100) NOT NULL,
    exchange VARCHAR(10) NOT NULL,
    sector_id INTEGER NOT NULL,
    PRIMARY KEY (ticker),
    FOREIGN KEY(sector_id) REFERENCES Sector ON DELETE NO ACTION
);

CREATE TABLE PriceHistory(
    ticker VARCHAR(10) NOT NULL,
    price_date DATE NOT NULL,
    open_price REAL NOT NULL,
    high_price REAL NOT NULL,
    low_price REAL NOT NULL,
    close_price REAL NOT NULL,
    volume INTEGER NOT NULL,
    PRIMARY KEY (ticker, price_date),
    FOREIGN KEY (ticker) REFERENCES Company ON DELETE CASCADE,
    CHECK (open_price > 0 AND high_price > 0 AND low_price > 0 AND close_price > 0),
    CHECK (volume >= 0),
    CHECK (low_price <= open_price AND open_price <= high_price),
    CHECK (low_price <= close_price AND close_price <= high_price)
);

CREATE TABLE Portfolio(
    portfolio_id INTEGER,
    user_id INTEGER NOT NULL,
    name VARCHAR(50) NOT NULL,
    created_date DATE NOT NULL,
    PRIMARY KEY(portfolio_id),
    FOREIGN KEY (user_id) REFERENCES Users ON DELETE NO ACTION,
    UNIQUE(user_id, name)
);

CREATE TABLE Watchlist(
    watchlist_id INTEGER,
    user_id INTEGER NOT NULL,
    name VARCHAR(50) NOT NULL,
    created_date DATE NOT NULL,
    PRIMARY KEY(watchlist_id),
    FOREIGN KEY(user_id) REFERENCES Users ON DELETE NO ACTION,
    UNIQUE(user_id, name)
);

CREATE TABLE Trade (
    trade_id INTEGER,
    portfolio_id INTEGER NOT NULL,
    ticker VARCHAR(10) NOT NULL,
    trade_type VARCHAR(4) NOT NULL,
    shares INTEGER NOT NULL,
    price_per_share REAL NOT NULL,
    trade_date DATE NOT NULL,
    PRIMARY KEY(trade_id),
    FOREIGN KEY(portfolio_id) REFERENCES Portfolio ON DELETE CASCADE,
    FOREIGN KEY(ticker) REFERENCES Company ON DELETE NO ACTION,
    CHECK(trade_type IN ('buy', 'sell')),
    CHECK (shares > 0),
    CHECK (price_per_share > 0)
);

CREATE TABLE WatchlistItem(
    watchlist_id INTEGER NOT NULL,
    ticker VARCHAR(10) NOT NULL,
    date_added DATE NOT NULL,
    PRIMARY KEY(watchlist_id, ticker),
    FOREIGN KEY (watchlist_id) REFERENCES Watchlist ON DELETE CASCADE,
    FOREIGN KEY(ticker) REFERENCES Company ON DELETE CASCADE
);

CREATE TABLE SectorTarget(
    portfolio_id INTEGER NOT NULL,
    sector_id INTEGER NOT NULL,
    target_percent REAL NOT NULL,
    PRIMARY KEY(portfolio_id, sector_id),
    FOREIGN KEY (portfolio_id) REFERENCES Portfolio ON DELETE CASCADE,
    FOREIGN KEY(sector_id) REFERENCES Sector ON DELETE NO ACTION,
    CHECK (target_percent >= 0 AND target_percent <= 100)
);

CREATE INDEX idx_trade_portfolio
ON Trade
USING BTREE(portfolio_id);

CREATE INDEX idx_trade_ticker
ON Trade
USING BTREE(ticker);

CREATE INDEX idx_company_sector
ON Company
USING BTREE(sector_id);

CREATE INDEX idx_watchlistitem_ticker
ON WatchlistItem
USING BTREE(ticker);

CREATE INDEX idx_pricehistory_date
ON PriceHistory
USING BTREE(price_date);
