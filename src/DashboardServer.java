import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DashboardServer {
    private final List<HttpServer> servers = new ArrayList<>();
    private final int port;
    private final StudentManager studentManager;
    private final AttendanceManager attendanceManager;
    private final ReportManager reportManager;
    private final Path dashboardDirectory;

    public DashboardServer(int port, Path dashboardDirectory, StudentManager studentManager,
            AttendanceManager attendanceManager, ReportManager reportManager) throws IOException {
        this.dashboardDirectory = dashboardDirectory;
        this.studentManager = studentManager;
        this.attendanceManager = attendanceManager;
        this.reportManager = reportManager;
        HttpServer ipv4Server = HttpServer.create(new InetSocketAddress(
                InetAddress.getByName("127.0.0.1"), port), 0);
        try {
            addListener(ipv4Server);
            HttpServer ipv6Server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getByName("::1"), ipv4Server.getAddress().getPort()), 0);
            addListener(ipv6Server);
        } catch (IOException | RuntimeException ex) {
            stop();
            throw ex;
        }
        this.port = ipv4Server.getAddress().getPort();
    }

    public void start() {
        for (HttpServer server : servers) {
            server.start();
        }
    }

    public void stop() {
        for (HttpServer server : servers) {
            server.stop(0);
        }
    }

    public int getPort() {
        return port;
    }

    private void addListener(HttpServer server) {
        server.createContext("/", this::handleRequest);
        servers.add(server);
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try {
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                if ("/api/dashboard".equals(path)) {
                    sendJson(exchange, 200, dashboardData());
                } else if ("/api/students".equals(path)) {
                    sendJson(exchange, 200, studentList());
                } else if ("/api/attendance".equals(path)) {
                    sendJson(exchange, 200, attendanceList(exchange));
                } else if ("/api/reports/shortages".equals(path)) {
                    sendJson(exchange, 200, shortageList());
                } else if ("/".equals(path) || "/index.html".equals(path)) {
                    sendFile(exchange, "index.html", "text/html; charset=utf-8");
                } else if ("/style.css".equals(path)) {
                    sendFile(exchange, "style.css", "text/css; charset=utf-8");
                } else if ("/script.js".equals(path)) {
                    sendFile(exchange, "script.js", "text/javascript; charset=utf-8");
                } else {
                    sendJson(exchange, 404, error("Not found."));
                }
            } else {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendJson(exchange, 405, error("Only GET requests are supported."));
            }
        } catch (IllegalArgumentException ex) {
            sendJson(exchange, 400, error(ex.getMessage()));
        } catch (RuntimeException ex) {
            ex.printStackTrace(System.err);
            sendJson(exchange, 500, error("Internal server error."));
        }
    }

    private Map<String, Object> dashboardData() {
        List<Map<String, Object>> students = studentList();
        List<Attendance> allRecords = attendanceManager.getAllRecords();
        int present = 0;
        int absent = 0;
        for (Attendance record : allRecords) {
            if (record.isPresent()) present++;
            else absent++;
        }

        List<Attendance> recent = new ArrayList<>(allRecords);
        recent.sort(Comparator.comparing(Attendance::getDate).reversed()
                .thenComparing(Attendance::getStudentId));
        if (recent.size() > 10) recent = new ArrayList<>(recent.subList(0, 10));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalStudents", students.size());
        result.put("totalPresentRecords", present);
        result.put("totalAbsentRecords", absent);
        result.put("overallAttendancePercentage",
                allRecords.isEmpty() ? 0.0 : present * 100.0 / allRecords.size());
        result.put("students", students);
        result.put("recentAttendance", attendanceRows(recent));
        result.put("shortageReport", shortageList());
        return result;
    }

    private List<Map<String, Object>> studentList() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ReportManager.StudentAttendance item : reportManager.getStudentAttendance()) {
            Map<String, Object> row = new LinkedHashMap<>();
            Student student = item.getStudent();
            ReportManager.AttendanceSummary summary = item.getSummary();
            row.put("id", student.getId());
            row.put("name", student.getName());
            row.put("rollNumber", student.getRollNumber());
            row.put("department", student.getDepartment());
            row.put("year", student.getYear());
            row.put("phoneNumber", student.getPhoneNumber());
            addSummary(row, summary);
            result.add(row);
        }
        return result;
    }

    private List<Map<String, Object>> attendanceList(HttpExchange exchange) {
        Map<String, String> parameters = queryParameters(exchange);
        String studentId = blankToNull(parameters.get("studentId"));
        String dateValue = blankToNull(parameters.get("date"));
        LocalDate date = dateValue == null ? null : LocalDateParser.requireNotFuture(dateValue);
        return attendanceRows(attendanceManager.getRecords(studentId, date));
    }

    private List<Map<String, Object>> attendanceRows(List<Attendance> records) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Attendance record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            Student student = studentManager.findById(record.getStudentId());
            row.put("studentId", record.getStudentId());
            row.put("studentName", student == null ? "Unknown student" : student.getName());
            row.put("rollNumber", student == null ? "" : student.getRollNumber());
            row.put("date", record.getDate().toString());
            row.put("status", record.getStatus());
            result.add(row);
        }
        return result;
    }

    private List<Map<String, Object>> shortageList() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ReportManager.StudentAttendance item : reportManager.getShortageReport()) {
            Map<String, Object> row = new LinkedHashMap<>();
            Student student = item.getStudent();
            row.put("studentId", student.getId());
            row.put("name", student.getName());
            row.put("rollNumber", student.getRollNumber());
            addSummary(row, item.getSummary());
            result.add(row);
        }
        return result;
    }

    private void addSummary(Map<String, Object> row,
            ReportManager.AttendanceSummary summary) {
        row.put("presentDays", summary.getPresentDays());
        row.put("absentDays", summary.getAbsentDays());
        row.put("totalDays", summary.getTotalDays());
        row.put("percentage", summary.getPercentage());
        row.put("eligible", summary.isEligible());
    }

    private Map<String, String> queryParameters(HttpExchange exchange) {
        Map<String, String> result = new LinkedHashMap<>();
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isEmpty()) return result;
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = pair.length == 1 ? ""
                    : URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            result.put(key, value);
        }
        return result;
    }

    private void sendFile(HttpExchange exchange, String name, String contentType)
            throws IOException {
        Path file = dashboardDirectory.resolve(name);
        if (!Files.isRegularFile(file)) {
            sendJson(exchange, 404, error("Dashboard file not found: " + name));
            return;
        }
        byte[] content = Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, content.length);
        try (java.io.OutputStream output = exchange.getResponseBody()) {
            output.write(content);
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        try {
            byte[] content = JsonUtil.stringify(value).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(status, content.length);
            try (java.io.OutputStream output = exchange.getResponseBody()) {
                output.write(content);
            }
        } catch (IllegalArgumentException ex) {
            byte[] content = JsonUtil.stringify(error(ex.getMessage()))
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(400, content.length);
            try (java.io.OutputStream output = exchange.getResponseBody()) {
                output.write(content);
            }
        } catch (RuntimeException ex) {
            ex.printStackTrace(System.err);
            byte[] content = JsonUtil.stringify(error("Internal server error."))
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(500, content.length);
            try (java.io.OutputStream output = exchange.getResponseBody()) {
                output.write(content);
            }
        }
    }

    private Map<String, String> error(String message) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("error", message);
        return result;
    }

    private String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
