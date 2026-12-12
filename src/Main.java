import java.io.IOException;
import java.net.BindException;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

public class Main {
    private static final Scanner INPUT = new Scanner(System.in);

    private final StudentManager students;
    private final AttendanceManager attendance;
    private final ReportManager reports;
    private final DashboardServer dashboard;

    private Main(StudentManager students, AttendanceManager attendance,
            ReportManager reports, DashboardServer dashboard) {
        this.students = students;
        this.attendance = attendance;
        this.reports = reports;
        this.dashboard = dashboard;
    }

    public static void main(String[] args) {
        DashboardServer dashboard = null;
        try {
            FileManager files = new FileManager(Paths.get("data"));
            StudentManager students = new StudentManager(files);
            AttendanceManager attendance = new AttendanceManager(files, students);
            ReportManager reports = new ReportManager(students, attendance);
            dashboard = new DashboardServer(8080, Paths.get("dashboard"), students,
                    attendance, reports);
            dashboard.start();
            System.out.println("AttendEase dashboard: http://localhost:8080");
            new Main(students, attendance, reports, dashboard).run();
        } catch (BindException ex) {
            System.err.println("Cannot start the dashboard: port 8080 is already in use. "
                    + "Close the other application using port 8080, then try again.");
        } catch (IOException ex) {
            System.err.println("Unable to start AttendEase: " + ex.getMessage());
        } finally {
            if (dashboard != null) dashboard.stop();
        }
    }

    private void run() {
        boolean running = true;
        while (running) {
            showMenu();
            String choice = prompt("Choose an option: ");
            try {
                switch (choice) {
                    case "1": registerStudent(); break;
                    case "2": viewStudents(); break;
                    case "3": searchStudents(); break;
                    case "4": markAttendance(); break;
                    case "5": viewAttendance(); break;
                    case "6": calculatePercentage(); break;
                    case "7": showShortageReport(); break;
                    case "8": updateStudent(); break;
                    case "9": deleteStudent(); break;
                    case "10": showDashboard(); break;
                    case "11":
                        running = false;
                        System.out.println("Goodbye.");
                        break;
                    default:
                        System.out.println("Please enter a menu number from 1 to 11.");
                }
            } catch (IOException ex) {
                System.err.println("Could not save the requested change: " + ex.getMessage());
            } catch (IllegalArgumentException | IllegalStateException ex) {
                System.out.println("Unable to complete that action: " + ex.getMessage());
            }
        }
    }

    private void showMenu() {
        System.out.println("\n========== AttendEase ==========");
        System.out.println("1. Register New Student");
        System.out.println("2. View All Students");
        System.out.println("3. Search Student");
        System.out.println("4. Mark Daily Attendance");
        System.out.println("5. View Attendance Records");
        System.out.println("6. Calculate Attendance Percentage");
        System.out.println("7. Generate Attendance Shortage Report");
        System.out.println("8. Update Student Details");
        System.out.println("9. Delete Student");
        System.out.println("10. Dashboard");
        System.out.println("11. Exit");
    }

    private void registerStudent() throws IOException {
        Student student = students.register(prompt("Student name: "),
                prompt("Roll number: "), prompt("Department: "),
                readYear("Year (1-6): "), prompt("Phone number: "));
        System.out.println("Registered " + student.getName() + " with ID "
                + student.getId() + ".");
    }

    private void viewStudents() {
        List<Student> all = students.getAllStudents();
        if (all.isEmpty()) {
            System.out.println("No students registered yet.");
            return;
        }
        System.out.printf("%-8s %-24s %-16s %-20s %-6s %-16s%n",
                "ID", "Name", "Roll No.", "Department", "Year", "Phone");
        for (Student student : all) printStudent(student);
    }

    private void printStudent(Student student) {
        System.out.printf("%-8s %-24s %-16s %-20s %-6d %-16s%n",
                student.getId(), student.getName(), student.getRollNumber(),
                student.getDepartment(), student.getYear(), student.getPhoneNumber());
    }

    private void searchStudents() {
        List<Student> matches = students.search(prompt("Search by ID, name or roll number: "));
        if (matches.isEmpty()) System.out.println("No matching students found.");
        else for (Student student : matches) printStudent(student);
    }

    private void markAttendance() throws IOException {
        if (students.getAllStudents().isEmpty()) {
            System.out.println("Register students before marking attendance.");
            return;
        }
        LocalDate date = readDate("Attendance date (YYYY-MM-DD): ");
        System.out.println("Enter P for present, A for absent, S to skip.");
        for (Student student : students.getAllStudents()) {
            Attendance existing = findAttendance(student.getId(), date);
            if (existing != null) {
                String correction = prompt(student.getName() + " already marked "
                        + existing.getStatus() + ". Enter P/A to correct or Enter to keep: ")
                        .trim().toUpperCase();
                if ("P".equals(correction) || "A".equals(correction)) {
                    attendance.correct(student.getId(), date, "P".equals(correction));
                    System.out.println("Updated attendance for " + student.getName() + ".");
                } else if (!correction.isEmpty()) {
                    System.out.println("Skipped " + student.getName()
                            + "; enter P, A, or leave blank.");
                }
                continue;
            }
            String status = prompt(student.getName() + " (" + student.getId() + "): ")
                    .trim().toUpperCase();
            if ("P".equals(status) || "A".equals(status)) {
                attendance.mark(student.getId(), date, "P".equals(status));
            } else if (!status.isEmpty() && !"S".equals(status)) {
                System.out.println("Skipped; enter P, A, or S.");
            }
        }
        System.out.println("Attendance saved. The dashboard refreshes automatically.");
    }

    private Attendance findAttendance(String studentId, LocalDate date) {
        for (Attendance record : attendance.getRecords(studentId, date)) return record;
        return null;
    }

    private void viewAttendance() throws IOException {
        String studentId = prompt("Student ID (blank for all students): ").trim();
        String dateText = prompt("Date YYYY-MM-DD (blank for all dates): ").trim();
        LocalDate date = dateText.isEmpty() ? null : readDateValue(dateText);
        List<Attendance> records = attendance.getRecords(
                studentId.isEmpty() ? null : studentId, date);
        if (records.isEmpty()) {
            System.out.println("No attendance records match those filters.");
            return;
        }
        System.out.printf("%-5s %-8s %-24s %-12s %-10s%n",
                "No.", "ID", "Student", "Date", "Status");
        for (int i = 0; i < records.size(); i++) {
            Attendance record = records.get(i);
            Student student = students.findById(record.getStudentId());
            System.out.printf("%-5d %-8s %-24s %-12s %-10s%n", i + 1,
                    record.getStudentId(), student == null ? "Unknown" : student.getName(),
                    record.getDate(), record.getStatus());
        }
        String selection = prompt("Record number to correct, or Enter to finish: ").trim();
        if (!selection.isEmpty()) {
            int index;
            try {
                index = Integer.parseInt(selection) - 1;
            } catch (NumberFormatException ex) {
                System.out.println("Record number must be a whole number.");
                return;
            }
            if (index < 0 || index >= records.size()) {
                System.out.println("Record number is out of range.");
                return;
            }
            String status = prompt("Correct status (P/A): ").trim().toUpperCase();
            if (!"P".equals(status) && !"A".equals(status)) {
                System.out.println("Status must be P or A; no change was made.");
                return;
            }
            Attendance selected = records.get(index);
            attendance.correct(selected.getStudentId(), selected.getDate(),
                    "P".equals(status));
            System.out.println("Attendance correction saved.");
        }
    }

    private void calculatePercentage() {
        String id = prompt("Student ID: ").trim();
        Student student = students.findById(id);
        if (student == null) {
            System.out.println("Student ID was not found.");
            return;
        }
        ReportManager.AttendanceSummary summary = reports.getSummary(id);
        printSummary(student, summary);
    }

    private void printSummary(Student student, ReportManager.AttendanceSummary summary) {
        String eligibility = summary.getTotalDays() == 0 ? "No attendance recorded"
                : summary.isEligible() ? "Eligible" : "Below 75% requirement";
        System.out.printf("%s (%s): Present %d, Absent %d, Total %d, Attendance %.2f%%, %s%n",
                student.getName(), student.getId(), summary.getPresentDays(),
                summary.getAbsentDays(), summary.getTotalDays(),
                summary.getPercentage(), eligibility);
    }

    private void showShortageReport() {
        List<ReportManager.StudentAttendance> shortage = reports.getShortageReport();
        if (shortage.isEmpty()) {
            System.out.println("No students are currently below the 75% requirement.");
            return;
        }
        System.out.printf("%-8s %-24s %-14s %-8s %-8s %-8s %-12s%n",
                "ID", "Name", "Roll No.", "Total", "Present", "Absent", "Attendance");
        for (ReportManager.StudentAttendance item : shortage) {
            Student student = item.getStudent();
            ReportManager.AttendanceSummary summary = item.getSummary();
            System.out.printf("%-8s %-24s %-14s %-8d %-8d %-8d %-11.2f%%%n",
                    student.getId(), student.getName(), student.getRollNumber(),
                    summary.getTotalDays(), summary.getPresentDays(),
                    summary.getAbsentDays(), summary.getPercentage());
        }
    }

    private void updateStudent() throws IOException {
        String id = prompt("Student ID to update: ").trim();
        Student student = students.findById(id);
        if (student == null) {
            System.out.println("Student ID was not found.");
            return;
        }
        String name = prompt("Name [" + student.getName() + "]: ");
        String roll = prompt("Roll number [" + student.getRollNumber() + "]: ");
        String department = prompt("Department [" + student.getDepartment() + "]: ");
        String yearText = prompt("Year [" + student.getYear() + "]: ");
        String phone = prompt("Phone [" + student.getPhoneNumber() + "]: ");
        students.update(id, name.isEmpty() ? student.getName() : name,
                roll.isEmpty() ? student.getRollNumber() : roll,
                department.isEmpty() ? student.getDepartment() : department,
                yearText.trim().isEmpty() ? student.getYear() : parseYear(yearText),
                phone.isEmpty() ? student.getPhoneNumber() : phone);
        System.out.println("Student details updated.");
    }

    private void deleteStudent() throws IOException {
        String id = prompt("Student ID to delete: ").trim();
        Student student = students.findById(id);
        if (student == null) {
            System.out.println("Student ID was not found.");
            return;
        }
        if (!"Y".equalsIgnoreCase(prompt("Delete " + student.getName()
                + " and their attendance records? (Y/N): ").trim())) {
            System.out.println("Delete cancelled.");
            return;
        }
        attendance.deleteForStudent(id);
        students.delete(id);
        System.out.println("Student and associated attendance records deleted.");
    }

    private void showDashboard() {
        System.out.println("Live dashboard: http://localhost:8080");
        System.out.println("It refreshes every 3 seconds while this application is running.");
        System.out.println("Students: " + students.getAllStudents().size()
                + ", attendance records: " + attendance.getAllRecords().size());
    }

    private LocalDate readDate(String label) {
        while (true) {
            try {
                return LocalDateParser.requireNotFuture(prompt(label).trim());
            } catch (IllegalArgumentException ex) {
                System.out.println(ex.getMessage());
            }
        }
    }

    private LocalDate readDateValue(String value) {
        try {
            return LocalDateParser.requireNotFuture(value);
        } catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
            return readDate("Enter a valid attendance date (YYYY-MM-DD): ");
        }
    }

    private int readYear(String label) {
        while (true) {
            try {
                return parseYear(prompt(label));
            } catch (IllegalArgumentException ex) {
                System.out.println(ex.getMessage());
            }
        }
    }

    private int parseYear(String value) {
        try {
            int year = Integer.parseInt(value.trim());
            if (year < 1 || year > 6) throw new IllegalArgumentException();
            return year;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Year must be a whole number from 1 to 6.");
        }
    }

    private String prompt(String label) {
        System.out.print(label);
        return INPUT.nextLine();
    }
}
