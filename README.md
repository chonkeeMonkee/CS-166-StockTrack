# StockTrack

A JavaFX desktop app for managing stock portfolios, trades, prices and
watchlists, backed by a PostgreSQL database.

## Requirements

- Java 17 or newer (JDK)
- Maven 3.8 or newer (IntelliJ and Eclipse include it)
- PostgreSQL 13 or newer, with `createdb` and `psql` on your PATH
- Python 3, only for the optional big-data step

Run every command below from the project folder (the one with `pom.xml`).

## 1. Create and load the database

```bash
createdb stocktrack
psql -d stocktrack -f create_db.sql
psql -d stocktrack -f load_data.sql
```

`create_db.sql` builds the tables, constraints and indexes. `load_data.sql`
loads the sample data from `data/*.csv`, so it must run from the project folder.

## 2. Configure the connection

Create a file named `db.properties` in the project folder with your own
PostgreSQL login:

```properties
db.url=jdbc:postgresql://localhost:5432/stocktrack
db.user=your_postgres_username
db.password=your_password
```

This file is listed in `.gitignore`, so your password is never committed.
Don't put it in `src/main/resources/stocktrack/db.properties`, which is
committed and holds only the shared defaults (user `postgres`, no password).

The app reads its settings in this order, and the first one found wins:

1. Environment variables `STOCKTRACK_DB_URL`, `STOCKTRACK_DB_USER` and
   `STOCKTRACK_DB_PASSWORD`
2. `db.properties` in the project folder
3. `src/main/resources/stocktrack/db.properties`

## 3. Run the automated tests

```bash
mvn compile exec:java
```

This runs `DbTester`, which calls every query, records test trades, breaks
each rule on purpose and checks the error message shown. It cleans up after
itself. The last line should read:

```
46 passed, 0 failed
```

## 4. Run the application

```bash
mvn javafx:run
```

In IntelliJ, open the folder as a Maven project and run the Maven goal
`javafx:run` from the Maven tool window.

On the login screen, pick an account (sign-in is an account picker, because
the schema has no password column):

| Account | What you'll see |
| --- | --- |
| `brandon_y`, `maria_l`, `devon_t` | Investors with portfolios, trades and watchlists |
| `sam_new` | An investor with no data yet (empty screens) |
| `admin_kim` | Administrator: also sees the Admin screen |

You can also create a new account from the login screen.

## Optional: constraint tests

`test_constraints.sql` demonstrates the schema's constraints: statements 1–11
fail on purpose, and the last part shows a cascade delete. Because it deletes
a portfolio, run it on a scratch copy rather than your working database:

```bash
createdb stocktrack_scratch
psql -d stocktrack_scratch -f create_db.sql
psql -d stocktrack_scratch -f load_data.sql
psql -d stocktrack_scratch -f test_constraints.sql
dropdb stocktrack_scratch
```

## Optional: reproduce the indexing analysis

This loads about 670,000 rows into a separate database, so the 2,000 test
users don't appear on the app's login screen.

```bash
createdb stocktrack_big
psql -d stocktrack_big -f create_db.sql
psql -d stocktrack_big -f load_data.sql
python3 big_fake_data.py
psql -d stocktrack_big -f big_data.sql
psql -d stocktrack_big -f indexing_analysis.sql > indexing_results.txt
```

On Windows, use `py big_fake_data.py` instead of `python3`.
`big_fake_data.py` writes its CSVs to `data_big/` (about 30 MB, not
committed). `load_data.sql` must run first, because the generated companies
use its sectors. Remove the database afterwards with `dropdb stocktrack_big`.

## Troubleshooting

- **"Can't connect to the database at …" on the login screen:** check that
  PostgreSQL is running and that `db.properties` has the right user and
  password, then click **Try again**.
- **Reset to the original sample data:** drop and rebuild the database.

  ```bash
  dropdb stocktrack
  createdb stocktrack
  psql -d stocktrack -f create_db.sql
  psql -d stocktrack -f load_data.sql
  ```

- **"ClassNotFoundException" or other stale-build errors:** rebuild from
  scratch with `mvn clean compile`.
