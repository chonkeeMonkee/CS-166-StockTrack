package stocktrack.db;

import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class DbConnector {
    private final String url;
    private final String user;
    private final String password;

    public DbConnector() {
        Properties props = new Properties();
        try (InputStream stream = DbConnector.class.getResourceAsStream("/stocktrack/db.properties")) {
            if (stream != null) props.load(stream);
        } catch (Exception ignored) { }
        Path localFile = Path.of("db.properties");
        if (Files.exists(localFile)) {
            try (Reader reader = Files.newBufferedReader(localFile)) { props.load(reader); } catch (Exception ignored) { }
        }
        url = readEnv("STOCKTRACK_DB_URL", props.getProperty("db.url", "jdbc:postgresql://localhost:5432/stocktrack"));
        user = readEnv("STOCKTRACK_DB_USER", props.getProperty("db.user", "postgres"));
        password = readEnv("STOCKTRACK_DB_PASSWORD", props.getProperty("db.password", ""));
    }

    private static String readEnv(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    public String url() { return url; }
}
