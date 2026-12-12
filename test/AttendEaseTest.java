import java.io.IOException;
import java.net.BindException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

public class AttendEaseTest {
    public static void main(String[] args) throws Exception {
        Path data = Files.createTempDirectory("attendease-test-");
        FileManager files = new FileManager(data);
        StudentManager students = new StudentManager(files);
        AttendanceManager attendance = new AttendanceManager(files, students);
        ReportManager reports = new ReportManager(students, attendance);

        Student alice = students.register("Alice, \"A\"", "R-001", "Computer Science",
                2, "+1234567890");
        Student bob = students.register("Bob", "R-002", "Mathematics", 1, "1234567890");
        Student charlie = students.register("Charlie", "R-003", "Physics", 3, "1234567890");
        check("S0001".equals(alice.getId()), "first generated ID");
        check("S0002".equals(bob.getId()), "second generated ID");

        expect(IllegalArgumentException.class, () -> students.register("Duplicate", "r-001",
                "Computer Science", 2, "1234567890"), "duplicate roll number");
        expect(IllegalArgumentException.class, () -> students.register("Bad", "R-004",
                "Physics", 7, "1234567890"), "year validation");
        check(students.search("r-002").size() == 1, "search by roll number");
        check(students.search("alice").size() == 1, "search by name");

        LocalDate firstDate = LocalDate.now().minusDays(4);
        for (int day = 0; day < 4; day++) {
            LocalDate date = firstDate.plusDays(day);
            attendance.mark(alice.getId(), date, day < 3);
            attendance.mark(bob.getId(), date, day == 0);
        }
        expect(IllegalStateException.class,
                () -> attendance.mark(alice.getId(), firstDate, true),
                "duplicate attendance prevention");
        expect(IllegalArgumentException.class,
                () -> attendance.mark(alice.getId(), LocalDate.now().plusDays(1), true),
                "future attendance rejection");
        expect(IllegalArgumentException.class,
                () -> LocalDateParser.requireNotFuture("not-a-date"), "date format validation");

        ReportManager.AttendanceSummary aliceBeforeCorrection = reports.getSummary(alice.getId());
        check(aliceBeforeCorrection.getPresentDays() == 3
                && aliceBeforeCorrection.getAbsentDays() == 1
                && aliceBeforeCorrection.getTotalDays() == 4, "attendance summary counts");
        check(aliceBeforeCorrection.getPercentage() == 75.0
                && aliceBeforeCorrection.isEligible(), "75 percent eligibility boundary");
        check(reports.getSummary(charlie.getId()).getTotalDays() == 0
                && !reports.getSummary(charlie.getId()).isEligible(),
                "empty attendance summary");

        check(attendance.correct(alice.getId(), firstDate.plusDays(3), true),
                "attendance correction");
        check(reports.getSummary(alice.getId()).getPercentage() == 100.0,
                "corrected percentage");
        check(!attendance.correct(alice.getId(), LocalDate.now().minusDays(20), true),
                "correction for a missing record");
        List<ReportManager.StudentAttendance> shortages = reports.getShortageReport();
        check(shortages.size() == 1 && bob.getId().equals(
                shortages.get(0).getStudent().getId()), "shortage report filtering and ordering");

        check(students.update(alice.getId(), "Alice Updated", "R-101", "Computing",
                4, "12345678901"), "student update");
        check("Computing".equals(students.findById(alice.getId()).getDepartment()),
                "updated student details");
        expect(IllegalArgumentException.class,
                () -> students.update(alice.getId(), "Alice", "R-002",
                        "Computing", 4, "12345678901"),
                "duplicate roll number during update");
        attendance.mark(charlie.getId(), LocalDate.now().minusDays(1), true);
        check(attendance.deleteForStudent(charlie.getId()), "delete attendance with student");
        check(students.delete(charlie.getId()), "student deletion");
        check(students.findById(charlie.getId()) == null, "deleted student is absent");

        FileManager reloadedFiles = new FileManager(data);
        StudentManager reloadedStudents = new StudentManager(reloadedFiles);
        AttendanceManager reloadedAttendance =
                new AttendanceManager(reloadedFiles, reloadedStudents);
        ReportManager reloadedReports = new ReportManager(reloadedStudents, reloadedAttendance);
        check(reloadedStudents.getAllStudents().size() == 2, "student persistence");
        check(reloadedAttendance.getAllRecords().size() == 8, "attendance persistence");
        check("Alice Updated".equals(reloadedStudents.findById(alice.getId()).getName()),
                "CSV quoting and student persistence");
        check(reloadedReports.getSummary(bob.getId()).getPercentage() == 25.0,
                "attendance percentage after restart");

        Files.write(data.resolve("students.csv"),
                java.util.Collections.singletonList("\"broken"),
                StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        Files.write(data.resolve("attendance.csv"),
                java.util.Collections.singletonList("bad,row"),
                StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        FileManager damagedFiles = new FileManager(data);
        StudentManager damageTolerantStudents = new StudentManager(damagedFiles);
        AttendanceManager damageTolerantAttendance =
                new AttendanceManager(damagedFiles, damageTolerantStudents);
        check(damageTolerantStudents.getAllStudents().size() == 2,
                "skip malformed student rows");
        check(damageTolerantAttendance.getAllRecords().size() == 8,
                "skip malformed attendance rows");

        verifyDashboard(damageTolerantStudents, damageTolerantAttendance);
        verifyEmptyDashboard(Files.createTempDirectory("attendease-empty-"));
        System.out.println("AttendEase tests passed.");
    }

    private static void verifyDashboard(StudentManager students,
            AttendanceManager attendance) throws Exception {
        ReportManager reports = new ReportManager(students, attendance);
        DashboardServer server = new DashboardServer(0, Path.of("dashboard"), students,
                attendance, reports);
        server.start();
        try {
            HttpClient client = HttpClient.newHttpClient();
            String base = "http://localhost:" + server.getPort();
            HttpResponse<String> page = get(client, base + "/");
            check(page.statusCode() == 200 && page.body().contains("AttendEase"),
                    "dashboard static page");
            check(get(client, "http://127.0.0.1:" + server.getPort()
                    + "/api/dashboard").statusCode() == 200,
                    "IPv4 loopback API");
            check(get(client, "http://[::1]:" + server.getPort()
                    + "/api/dashboard").statusCode() == 200,
                    "IPv6 loopback API");
            check(get(client, base + "/style.css").statusCode() == 200,
                    "dashboard stylesheet");
            check(get(client, base + "/script.js").statusCode() == 200,
                    "dashboard JavaScript");

            HttpResponse<String> dashboard = get(client, base + "/api/dashboard");
            check(dashboard.statusCode() == 200
                    && dashboard.body().contains("\"totalStudents\":2")
                    && dashboard.body().contains("\"totalPresentRecords\":5")
                    && dashboard.body().contains("\"totalAbsentRecords\":3"),
                    "dashboard API contains persisted application data");
            check(get(client, base + "/api/students").body().contains("Alice Updated"),
                    "student list API");
            check(get(client, base + "/api/attendance?studentId=S0001").body()
                    .contains("Present"), "attendance filtering API");
            check(get(client, base + "/api/reports/shortages").body()
                    .contains("\"studentId\":\"S0002\""), "shortage API");
            check(get(client, base + "/api/attendance?date=tomorrow").statusCode() == 400,
                    "invalid API date error response");

            Student added = students.register("Live Update", "R-NEW", "Biology",
                    1, "1234567890");
            attendance.mark(added.getId(), LocalDate.now(), true);
            HttpResponse<String> updated = get(client, base + "/api/dashboard");
            check(updated.body().contains(added.getId())
                    && updated.body().contains("\"totalStudents\":3")
                    && updated.body().contains("\"totalPresentRecords\":6"),
                    "dashboard reflects console manager changes immediately");
            expect(BindException.class,
                    () -> new DashboardServer(server.getPort(), Path.of("dashboard"),
                            students, attendance, reports),
                    "occupied dashboard port");
        } finally {
            server.stop();
        }
        expect(IOException.class, () -> get(HttpClient.newHttpClient(),
                "http://127.0.0.1:" + server.getPort() + "/api/dashboard"),
                "server shutdown closes IPv4 listener");
        expect(IOException.class, () -> get(HttpClient.newHttpClient(),
                "http://[::1]:" + server.getPort() + "/api/dashboard"),
                "server shutdown closes IPv6 listener");
    }

    private static void verifyEmptyDashboard(Path data) throws Exception {
        FileManager files = new FileManager(data);
        StudentManager students = new StudentManager(files);
        AttendanceManager attendance = new AttendanceManager(files, students);
        DashboardServer server = new DashboardServer(0, Path.of("dashboard"), students,
                attendance, new ReportManager(students, attendance));
        server.start();
        try {
            HttpResponse<String> result = get(HttpClient.newHttpClient(),
                    "http://localhost:" + server.getPort() + "/api/dashboard");
            check(result.statusCode() == 200 && result.body().contains("\"students\":[]")
                    && result.body().contains("\"shortageReport\":[]"),
                    "empty dashboard API");
        } finally {
            server.stop();
        }
    }

    private static HttpResponse<String> get(HttpClient client, String url)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void expect(Class<? extends Throwable> expected, CheckedAction action,
            String description) throws Exception {
        try {
            action.run();
        } catch (Throwable ex) {
            if (expected.isInstance(ex)) return;
            throw new AssertionError(description + " threw " + ex, ex);
        }
        throw new AssertionError(description + " did not throw " + expected.getSimpleName());
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface CheckedAction {
        void run() throws Exception;
    }
}
