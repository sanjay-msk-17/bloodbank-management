package bloodbank;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

/** Minimal JSON writer so the project needs no extra jar files. */
public class Json {

    public static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String message(String text) {
        return "{\"message\":\"" + escape(text) + "\"}";
    }

    public static String error(String text) {
        return "{\"error\":\"" + escape(text) + "\"}";
    }

    /** Converts every row of a ResultSet into a JSON array of objects. */
    public static String fromResultSet(ResultSet rs) throws SQLException {
        ResultSetMetaData md = rs.getMetaData();
        int cols = md.getColumnCount();
        StringBuilder sb = new StringBuilder("[");
        boolean firstRow = true;
        while (rs.next()) {
            if (!firstRow) sb.append(',');
            firstRow = false;
            sb.append('{');
            for (int i = 1; i <= cols; i++) {
                if (i > 1) sb.append(',');
                sb.append('"').append(md.getColumnLabel(i)).append("\":");
                Object v = rs.getObject(i);
                if (v == null)                sb.append("null");
                else if (v instanceof Number) sb.append(v);
                else                          sb.append('"').append(escape(v.toString())).append('"');
            }
            sb.append('}');
        }
        return sb.append(']').toString();
    }
}
