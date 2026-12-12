\copy Users         FROM 'data/users.csv'         WITH DELIMITER ',' CSV HEADER
\copy Sector        FROM 'data/sector.csv'        WITH DELIMITER ',' CSV HEADER
\copy Company       FROM 'data/company.csv'       WITH DELIMITER ',' CSV HEADER
\copy PriceHistory  FROM 'data/pricehistory.csv'  WITH DELIMITER ',' CSV HEADER
\copy Portfolio     FROM 'data/portfolio.csv'     WITH DELIMITER ',' CSV HEADER
\copy Watchlist     FROM 'data/watchlist.csv'     WITH DELIMITER ',' CSV HEADER
\copy Trade         FROM 'data/trade.csv'         WITH DELIMITER ',' CSV HEADER
\copy WatchlistItem FROM 'data/watchlistitem.csv' WITH DELIMITER ',' CSV HEADER
\copy SectorTarget  FROM 'data/sectortarget.csv'  WITH DELIMITER ',' CSV HEADER

SELECT 'Users' AS table_name, COUNT(*) AS row_count FROM Users
UNION ALL SELECT 'Sector',        COUNT(*) FROM Sector
UNION ALL SELECT 'Company',       COUNT(*) FROM Company
UNION ALL SELECT 'PriceHistory',  COUNT(*) FROM PriceHistory
UNION ALL SELECT 'Portfolio',     COUNT(*) FROM Portfolio
UNION ALL SELECT 'Watchlist',     COUNT(*) FROM Watchlist
UNION ALL SELECT 'Trade',         COUNT(*) FROM Trade
UNION ALL SELECT 'WatchlistItem', COUNT(*) FROM WatchlistItem
UNION ALL SELECT 'SectorTarget',  COUNT(*) FROM SectorTarget;