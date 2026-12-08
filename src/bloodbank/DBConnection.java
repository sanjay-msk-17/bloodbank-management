package bloodbank;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens JDBC connections to the MySQL database.
 * Credentials are read from db.properties in the project folder (not committed to git;
 * copy db.properties.example to db.properties and fill it in). The environment variables
 * DB_URL, DB_USER and DB_PASSWORD override the file when set.
 */
public class DBConnection {

    private static final String URL;
    private static final String USER;
    private static final String PASSWORD;

    static {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream("db.properties")) {
            p.load(in);
        } catch (IOException e) {
            System.err.println("db.properties not found - using environment variables / defaults.");
        }
        URL = setting("DB_URL", p.getProperty("db.url",
                "jdbc:mysql://localhost:3306/bloodbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"));
        USER = setting("DB_USER", p.getProperty("db.user", "root"));
        PASSWORD = setting("DB_PASSWORD", p.getProperty("db.password", ""));
    }

    private static String setting(String env, String fallback) {
        String v = System.getenv(env);
        return (v == null || v.isEmpty()) ? fallback : v;
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}
