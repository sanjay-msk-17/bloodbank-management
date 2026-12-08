package bloodbank;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Blood requests from hospitals and patients. */
public class RequestDAO {

    public static String list(String status) throws SQLException {
        String sql = "SELECT id, patient_name, hospital, blood_group, units, contact, urgency, status, "
                   + "DATE_FORMAT(requested_at, '%d %b %Y') AS requested_on "
                   + "FROM requests WHERE (? = '' OR status = ?) "
                   + "ORDER BY FIELD(status,'Pending','Approved','Rejected'), "
                   + "FIELD(urgency,'Critical','Urgent','Normal'), id DESC";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, status);
            try (ResultSet rs = ps.executeQuery()) {
                return Json.fromResultSet(rs);
            }
        }
    }

    public static void add(String patient, String hospital, String group, int units,
                           String contact, String urgency) throws SQLException {
        String sql = "INSERT INTO requests (patient_name, hospital, blood_group, units, contact, urgency) "
                   + "VALUES (?,?,?,?,?,?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, patient);
            ps.setString(2, hospital);
            ps.setString(3, group);
            ps.setInt(4, units);
            ps.setString(5, contact);
            ps.setString(6, urgency);
            ps.executeUpdate();
        }
    }

    /** Approves a pending request and takes the units out of stock (one transaction). */
    public static void approve(int id) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                String group;
                int units;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT blood_group, units, status FROM requests WHERE id = ? FOR UPDATE")) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new HttpError(404, "That request no longer exists.");
                        if (!"Pending".equals(rs.getString("status")))
                            throw new HttpError(400, "This request has already been processed.");
                        group = rs.getString("blood_group");
                        units = rs.getInt("units");
                    }
                }

                int available;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT units FROM blood_stock WHERE blood_group = ? FOR UPDATE")) {
                    ps.setString(1, group);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        available = rs.getInt(1);
                    }
                }
                if (available < units) {
                    throw new HttpError(409, "Only " + available + " unit(s) of " + group
                            + " in stock, but " + units + " requested. Record more donations first.");
                }

                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE blood_stock SET units = units - ? WHERE blood_group = ?")) {
                    ps.setInt(1, units);
                    ps.setString(2, group);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE requests SET status = 'Approved' WHERE id = ?")) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }
    }

    public static void reject(int id) throws SQLException {
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE requests SET status = 'Rejected' WHERE id = ? AND status = 'Pending'")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() == 0)
                throw new HttpError(400, "This request has already been processed.");
        }
    }
}
