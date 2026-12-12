\echo 'QUERY 1: all trades in one portfolio'
\echo

DROP INDEX IF EXISTS idx_trade_portfolio;
\echo 
EXPLAIN ANALYZE
SELECT * FROM Trade WHERE portfolio_id = 2500 ORDER BY trade_date DESC;

CREATE INDEX idx_trade_portfolio ON Trade USING BTREE (portfolio_id);
ANALYZE Trade;
\echo '--- AFTER (idx_trade_portfolio) ---'
EXPLAIN ANALYZE
SELECT * FROM Trade WHERE portfolio_id = 2500 ORDER BY trade_date DESC;

\echo 'QUERY 2: every closing price on one date'
\echo
\echo
\echo

DROP INDEX IF EXISTS idx_pricehistory_date;
\echo
EXPLAIN ANALYZE
SELECT ticker, close_price FROM PriceHistory WHERE price_date = DATE '2026-11-17';

CREATE INDEX idx_pricehistory_date ON PriceHistory USING BTREE (price_date);
ANALYZE PriceHistory;
\echo
EXPLAIN ANALYZE
SELECT ticker, close_price FROM PriceHistory WHERE price_date = DATE '2026-11-17';

\echo 'QUERY 3: an index that does NOT help'
\echo

DROP INDEX IF EXISTS idx_trade_type;
\echo
EXPLAIN ANALYZE
SELECT COUNT(*) FROM Trade WHERE trade_type = 'buy';

CREATE INDEX idx_trade_type ON Trade USING BTREE (trade_type);
ANALYZE Trade;
\echo
EXPLAIN ANALYZE
SELECT COUNT(*) FROM Trade WHERE trade_type = 'buy';

DROP INDEX idx_trade_type;

\echo 'Index sizes (the storage trade-off)'
SELECT indexname, pg_size_pretty(pg_relation_size(indexname::regclass)) AS size
FROM pg_indexes WHERE tablename IN ('trade', 'pricehistory') ORDER BY indexname;