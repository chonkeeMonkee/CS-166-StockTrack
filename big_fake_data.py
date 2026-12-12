import csv
import math
import os
from datetime import date, timedelta

NUM_COMPANIES = 500
NUM_DAYS = 730 
FIRST_DAY = date(2024, 11, 18)
NUM_USERS = 2000
NUM_PORTFOLIOS = 4000
NUM_TRADES = 300000 

os.makedirs("data_big", exist_ok = True)

def ticker_for(n):
    return "T" + str(n).zfill(4)

with open("data_big/company_big.csv", "w", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["ticker", "company_name", "exchange", "sector_id"])
    for n in range(1, NUM_COMPANIES + 1):
        sector_id = (n % 6) + 1
        writer.writerow([ticker_for(n), "Test Company " + str(n), "NYSE", sector_id])

with open("data_big/pricehistory_big.csv", "w", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["ticker", "price_date", "open_price", "high_price", "low_price", "close_price", "volume"])
    for n in range(1, NUM_COMPANIES + 1):
        base_price = 20 + (n % 400)
        for d in range(NUM_DAYS):
            close_price = base_price * (1 + 0.10 * math.sin(d / 10.0 + n))
            open_price = base_price * (1 + 0.10 * math.sin((d - 1) / 10.0 + n))
            high_price = max(open_price, close_price) * 1.01
            low_price = min(open_price, close_price) * 0.99
            volume = 100000 + (n * 37 + d * 11) % 900000
            price_date = FIRST_DAY + timedelta(days=d)
            writer.writerow([ticker_for(n), price_date.isoformat(),
                             round(open_price, 2), round(high_price, 2),
                             round(low_price, 2), round(close_price, 2), volume])

with open("data_big/users_big.csv", "w", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["user_id", "username", "email", "role", "join_date"])
    for user_id in range(1001, 1001 + NUM_USERS):
        writer.writerow([user_id, "user" + str(user_id), "user" + str(user_id) + "@example.com", "investor", "2024-01-01"])

with open("data_big/portfolio_big.csv", "w", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["portfolio_id", "user_id", "name", "created_date"])
    for portfolio_id in range(1001, 1001 + NUM_PORTFOLIOS):
        owner = 1001 + (portfolio_id - 1001) % NUM_USERS
        writer.writerow([portfolio_id, owner, "Portfolio " + str(portfolio_id), "2024-06-01"])

with open("data_big/trade_big.csv", "w", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["trade_id", "portfolio_id", "ticker", "trade_type", "shares", "price_per_share", "trade_date"])
    for trade_id in range(1001, 1001 + NUM_TRADES):
        portfolio_id = 1001 + trade_id % NUM_PORTFOLIOS
        ticker = ticker_for((trade_id % NUM_COMPANIES) + 1)
        shares = 1 + trade_id % 50
        price_per_share = 10 + trade_id % 300
        trade_date = FIRST_DAY + timedelta(days=trade_id % NUM_DAYS)
        writer.writerow([trade_id, portfolio_id, ticker, "buy", shares, price_per_share, trade_date.isoformat()])

print("Done. Wrote 5 files to data_big/")