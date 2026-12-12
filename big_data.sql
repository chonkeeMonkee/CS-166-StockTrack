\copy Company FROM 'data_big/company_big.csv' WITH DELIMITER ',' CSV HEADER;
\copy PriceHistory FROM 'data_big/pricehistory_big.csv' WITH DELIMITER ',' CSV HEADER;
\copy Users FROM 'data_big/users_big.csv' WITH DELIMITER ',' CSV HEADER;
\copy Portfolio FROM 'data_big/portfolio_big.csv' WITH DELIMITER ',' CSV HEADER;
\copy Trade FROM 'data_big/trade_big.csv' WITH DELIMITER ',' CSV HEADER;

SELECT 'Company' AS table_name, COUNT(*) as row_count FROM Company
UNION ALL
SELECT 'PriceHistory', COUNT(*) FROM PriceHistory
UNION ALL
SELECT 'Users', COUNT(*) FROM Users
UNION ALL
SELECT 'Portfolio', COUNT(*) FROM Portfolio
UNION ALL
SELECT 'Trade', COUNT(*) FROM Trade