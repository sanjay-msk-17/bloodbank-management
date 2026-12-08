package bloodbank;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Blood stock, dashboard numbers and donations. */
public class InventoryDAO {

    /** A donor must wait this many days between two donations. */
    private static final int MIN_GAP_DAYS = 90;

    public static String stock() throws SQLException {
        String sql = "SELECT blood_group, units FROM blood_stock "
                   + "ORDER BY FIELD(blood_group,'A+','A-','B+','B-','AB+','AB-','O+','O-')";
        return query(sql);
    }

    public static String stats() throws SQLException {
        String sql = "SELECT (SELECT COUNT(*) FROM donors) AS donors, "
                   + "(SELECT COALESCE(SUM(units),0) FROM blood_stock) AS total_units, "
                   + "(SELECT COUNT(*) FROM requests WHERE status = 'Pending') AS pending, "
                   + "(SELECT COUNT(*) FROM requests WHERE status = 'Approved') AS fulfilled";
        return query(sql);
    }

    public static String donations() throws SQLException {
        String sql = "SELECT d.id, dn.name AS donor_name, d.blood_group, d.units, d.donation_date "
                   + "FROM donations d JOIN donors dn ON dn.id = d.donor_id "
                   + "ORDER BY d.donation_date DESC, d.id DESC LIMIT 100";
        return query(sql);
    }

    /**
     * Records a donation, adds the units to stock and updates the donor's last donation date.
     * All three changes happen in ONE transaction: either everything is saved or nothing is.
     */
    public static void addDonation(int donorId, int units, LocalDate date) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                String group;
                Date last;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT blood_group, last_donation FROM donors WHERE id = ? FOR UPDATE")) {
                    ps.setInt(1, donorId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new HttpError(404, "That donor no longer exists.");
                        group = rs.getString("blood_group");
                        last = rs.getDate("last_donation");
                    }
                }

                if (last != null && ChronoUnit.DAYS.between(last.toLocalDate(), date) < MIN_GAP_DAYS) {
                    throw new HttpError(400, "This donor gave blood on " + last
                            + ". Donors must wait " + MIN_GAP_DAYS + " days between donations.");
                }

                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO donations (donor_id, blood_group, units, donation_date) VALUES (?,?,?,?)")) {
                    ps.setInt(1, donorId);
                    ps.setString(2, group);
                    ps.setInt(3, units);
                    ps.setDate(4, Date.valueOf(date));
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE blood_stock SET units = units + ? WHERE blood_group = ?")) {
                    ps.setInt(1, units);
                    ps.setString(2, group);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE donors SET last_donation = ? WHERE id = ?")) {
                    ps.setDate(1, Date.valueOf(date));
                    ps.setInt(2, donorId);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }
    }

    private static String query(String sql) throws SQLException {
        try (Connection c = DBConnection.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return Json.fromResultSet(rs);
        }
    }
}
