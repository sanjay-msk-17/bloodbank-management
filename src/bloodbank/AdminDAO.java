package bloodbank;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class AdminDAO {

    /** Returns true when the username and password match a row in the admins table. */
    public static boolean login(String username, String password) throws SQLException {
        String sql = "SELECT 1 FROM admins WHERE username = ? AND password_hash = SHA2(?, 256)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }
}
