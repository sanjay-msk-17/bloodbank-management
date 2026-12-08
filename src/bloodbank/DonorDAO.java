package bloodbank;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** All database work for the donors table. */
public class DonorDAO {

    public static String list(String search, String group) throws SQLException {
        String sql = "SELECT id, name, age, gender, blood_group, phone, city, last_donation "
                   + "FROM donors "
                   + "WHERE (name LIKE ? OR city LIKE ? OR phone LIKE ?) "
                   + "AND (? = '' OR blood_group = ?) "
                   + "ORDER BY id DESC";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            String like = "%" + search + "%";
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, like);
            ps.setString(4, group);
            ps.setString(5, group);
            try (ResultSet rs = ps.executeQuery()) {
                return Json.fromResultSet(rs);
            }
        }
    }

    public static void add(String name, int age, String gender, String group,
                           String phone, String city) throws SQLException {
        String sql = "INSERT INTO donors (name, age, gender, blood_group, phone, city) VALUES (?,?,?,?,?,?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, age);
            ps.setString(3, gender);
            ps.setString(4, group);
            ps.setString(5, phone);
            ps.setString(6, city);
            ps.executeUpdate();
        }
    }

    public static void delete(int id) throws SQLException {
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM donors WHERE id = ?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0) throw new HttpError(404, "That donor no longer exists.");
        }
    }
}
