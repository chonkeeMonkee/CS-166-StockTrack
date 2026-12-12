INSERT INTO Users VALUES (1, 'new_person', 'new@example.com', 'investor', '2026-01-01');

INSERT INTO Users VALUES (6, 'copycat', 'brandon@example.com', 'investor', '2026-01-01');

INSERT INTO Users VALUES (7, 'boss_man', 'boss@example.com', 'boss', '2026-01-01');

INSERT INTO Company VALUES ('META', NULL, 'NASDAQ', 1);

INSERT INTO Company VALUES ('META', 'Meta Platforms', 'NASDAQ', 99);

INSERT INTO Trade VALUES (16, 1, 'AAPL', 'buy', -5, 230.00, '2026-11-01');

INSERT INTO Trade VALUES (17, 1, 'AAPL', 'hold', 5, 230.00, '2026-11-01');

INSERT INTO PriceHistory VALUES ('AAPL', '2026-11-18', 236.00, 230.00, 229.00, 237.00, 50000000);

INSERT INTO WatchlistItem VALUES (1, 'AAPL', '2026-11-01');

INSERT INTO SectorTarget VALUES (2, 2, 150);

DELETE FROM Sector WHERE sector_id = 1;

SELECT COUNT(*) AS trades_in_portfolio_5_before FROM Trade WHERE portfolio_id = 5;
DELETE FROM Portfolio WHERE portfolio_id = 5;
SELECT COUNT(*) AS trades_in_portfolio_5_after FROM Trade WHERE portfolio_id = 5;