package bloodbank;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Starts a small web server (built into the JDK, nothing to install) that
 *  1. serves the HTML/CSS/JS files from the "web" folder, and
 *  2. answers the /api/... requests by calling the DAO classes (JDBC -> MySQL).
 */
public class Main {

    static final int PORT = 8080;
    static final Path WEB_ROOT = Paths.get("web").toAbsolutePath().normalize();
    static final Set<String> TOKENS = Collections.synchronizedSet(new HashSet<>());
    static final List<String> GROUPS = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    static final List<String> GENDERS = List.of("Male", "Female", "Other");
    static final List<String> URGENCIES = List.of("Normal", "Urgent", "Critical");
    static final List<String> STATUSES = List.of("Pending", "Approved", "Rejected");

    /** One API endpoint: receives the HTTP method + form/query parameters, returns JSON text. */
    interface Api {
        String handle(String method, Map<String, String> p) throws Exception;
    }

    public static void main(String[] args) throws IOException {
        if (!Files.isDirectory(WEB_ROOT)) {
            System.err.println("Cannot find the 'web' folder at: " + WEB_ROOT);
            System.err.println("Run the program from the project root (the folder that contains 'web' and 'src').");
            return;
        }
        checkDatabase();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", Main::serveStatic);

        route(server, "/api/login", false, (m, p) -> {
            requireMethod(m, "POST");
            String user = text(p, "username", "Username", 50);
            String pass = text(p, "password", "Password", 100);
            if (!AdminDAO.login(user, pass)) throw new HttpError(401, "Wrong username or password.");
            String token = UUID.randomUUID().toString();
            TOKENS.add(token);
            return "{\"token\":\"" + token + "\"}";
        });
        route(server, "/api/stats", true, (m, p) -> InventoryDAO.stats());
        route(server, "/api/stock", true, (m, p) -> InventoryDAO.stock());
        route(server, "/api/donors", true, Main::donors);
        route(server, "/api/donations", true, Main::donations);
        route(server, "/api/requests", true, Main::requests);
        route(server, "/api/requests/approve", true, (m, p) -> {
            requireMethod(m, "POST");
            RequestDAO.approve(intOf(p, "id"));
            return Json.message("Request approved.");
        });
        route(server, "/api/requests/reject", true, (m, p) -> {
            requireMethod(m, "POST");
            RequestDAO.reject(intOf(p, "id"));
            return Json.message("Request rejected.");
        });

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
        System.out.println("Blood Bank is running. Open http://localhost:" + PORT + " in your browser.");
    }

    // ------------------------------------------------------------------ endpoints

    static String donors(String m, Map<String, String> p) throws Exception {
        switch (m) {
            case "GET":
                return DonorDAO.list(p.getOrDefault("search", "").trim(), group(p, "group", false));
            case "POST": {
                String name = text(p, "name", "Name", 60);
                int age = intOf(p, "age");
                if (age < 18 || age > 65) throw new HttpError(400, "Donors must be between 18 and 65 years old.");
                String gender = p.getOrDefault("gender", "");
                if (!GENDERS.contains(gender)) throw new HttpError(400, "Choose a gender.");
                String bg = group(p, "blood_group", true);
                String phone = phone(p, "phone");
                String city = text(p, "city", "City", 50);
                DonorDAO.add(name, age, gender, bg, phone, city);
                return Json.message("Donor registered.");
            }
            case "DELETE":
                DonorDAO.delete(intOf(p, "id"));
                return Json.message("Donor deleted.");
            default:
                throw new HttpError(405, "Method not allowed.");
        }
    }

    static String donations(String m, Map<String, String> p) throws Exception {
        if (m.equals("GET")) return InventoryDAO.donations();
        requireMethod(m, "POST");
        int donorId = intOf(p, "donor_id");
        int units = intOf(p, "units");
        if (units < 1 || units > 3) throw new HttpError(400, "Units per donation must be between 1 and 3.");
        LocalDate date;
        String raw = p.getOrDefault("date", "").trim();
        try {
            date = raw.isEmpty() ? LocalDate.now() : LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            throw new HttpError(400, "Enter the date as yyyy-mm-dd.");
        }
        if (date.isAfter(LocalDate.now())) throw new HttpError(400, "The donation date can't be in the future.");
        InventoryDAO.addDonation(donorId, units, date);
        return Json.message("Donation recorded.");
    }

    static String requests(String m, Map<String, String> p) throws Exception {
        if (m.equals("GET")) {
            String status = p.getOrDefault("status", "").trim();
            if (!status.isEmpty() && !STATUSES.contains(status)) throw new HttpError(400, "Unknown status.");
            return RequestDAO.list(status);
        }
        requireMethod(m, "POST");
        String patient = text(p, "patient_name", "Patient name", 60);
        String hospital = text(p, "hospital", "Hospital", 80);
        String bg = group(p, "blood_group", true);
        int units = intOf(p, "units");
        if (units < 1 || units > 10) throw new HttpError(400, "Units requested must be between 1 and 10.");
        String contact = phone(p, "contact");
        String urgency = p.getOrDefault("urgency", "Normal");
        if (!URGENCIES.contains(urgency)) throw new HttpError(400, "Choose an urgency.");
        RequestDAO.add(patient, hospital, bg, units, contact, urgency);
        return Json.message("Request submitted.");
    }

    // ------------------------------------------------------------------ input helpers

    static void requireMethod(String actual, String expected) {
        if (!actual.equals(expected)) throw new HttpError(405, "Method not allowed.");
    }

    static String text(Map<String, String> p, String key, String label, int max) {
        String v = p.getOrDefault(key, "").trim();
        if (v.isEmpty()) throw new HttpError(400, label + " is required.");
        if (v.length() > max) throw new HttpError(400, label + " can be at most " + max + " characters.");
        return v;
    }

    static int intOf(Map<String, String> p, String key) {
        try {
            return Integer.parseInt(p.getOrDefault(key, "").trim());
        } catch (NumberFormatException e) {
            throw new HttpError(400, "Enter a valid number for " + key.replace('_', ' ') + ".");
        }
    }

    static String group(Map<String, String> p, String key, boolean required) {
        String g = p.getOrDefault(key, "").trim();
        if (g.isEmpty() && !required) return "";
        if (!GROUPS.contains(g)) throw new HttpError(400, "Choose a blood group.");
        return g;
    }

    static String phone(Map<String, String> p, String key) {
        String v = p.getOrDefault(key, "").trim();
        if (!v.matches("\\d{10}")) throw new HttpError(400, "Enter a 10-digit phone number.");
        return v;
    }

    // ------------------------------------------------------------------ server plumbing

    /** Registers an API endpoint: checks the login token, parses parameters, turns errors into JSON. */
    static void route(HttpServer server, String path, boolean needsLogin, Api api) {
        server.createContext(path, ex -> {
            int status = 200;
            String body;
            try {
                if (needsLogin) {
                    String token = ex.getRequestHeaders().getFirst("X-Auth-Token");
                    if (token == null || !TOKENS.contains(token)) throw new HttpError(401, "Please sign in again.");
                }
                Map<String, String> params = parse(ex.getRequestURI().getRawQuery());
                params.putAll(parse(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
                body = api.handle(ex.getRequestMethod(), params);
            } catch (HttpError e) {
                status = e.status;
                body = Json.error(e.getMessage());
            } catch (Exception e) {
                e.printStackTrace();
                status = 500;
                body = Json.error("Server error: " + e.getMessage());
            }
            send(ex, status, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
        });
    }

    /** Reads "a=1&b=2" (URL-encoded) into a map. */
    static Map<String, String> parse(String s) {
        Map<String, String> map = new HashMap<>();
        if (s == null || s.isEmpty()) return map;
        for (String pair : s.split("&")) {
            int i = pair.indexOf('=');
            if (i < 0) continue;
            map.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
        }
        return map;
    }

    /** Serves files from the web folder (html, css, js...). */
    static void serveStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/login.html";
        Path file = WEB_ROOT.resolve(path.substring(1)).normalize();
        if (!file.startsWith(WEB_ROOT) || !Files.isRegularFile(file)) {
            send(ex, 404, "text/plain; charset=utf-8", "Page not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        send(ex, 200, contentType(file.getFileName().toString()), Files.readAllBytes(file));
    }

    static String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".css"))  return "text/css; charset=utf-8";
        if (name.endsWith(".js"))   return "application/javascript; charset=utf-8";
        if (name.endsWith(".svg"))  return "image/svg+xml";
        if (name.endsWith(".png"))  return "image/png";
        if (name.endsWith(".ico"))  return "image/x-icon";
        return "application/octet-stream";
    }

    static void send(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        }
        ex.close();
    }

    /** Prints a friendly message at start-up if MySQL can't be reached. */
    static void checkDatabase() {
        try (java.sql.Connection c = DBConnection.getConnection()) {
            System.out.println("Connected to MySQL.");
        } catch (Exception e) {
            System.err.println("WARNING: could not connect to MySQL -> " + e.getMessage());
            System.err.println("Check that MySQL is running, database/schema.sql has been run,");
            System.err.println("the password in DBConnection.java is correct, and the MySQL Connector/J jar is inside lib/.");
        }
    }
}
