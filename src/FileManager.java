import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public class FileManager {
    private final Path dataDirectory;
    private final Path studentsFile;
    private final Path attendanceFile;
    private final Path sequenceFile;

    public FileManager(Path dataDirectory) throws IOException {
        this.dataDirectory = dataDirectory;
        this.studentsFile = dataDirectory.resolve("students.csv");
        this.attendanceFile = dataDirectory.resolve("attendance.csv");
        this.sequenceFile = dataDirectory.resolve("student-sequence.txt");
        Files.createDirectories(dataDirectory);
        ensureFile(studentsFile, "id,name,rollNumber,department,year,phoneNumber");
        ensureFile(attendanceFile, "studentId,date,status");
    }

    public synchronized List<Student> loadStudents() throws IOException {
        List<Student> students = new ArrayList<>();
        List<String> lines = Files.readAllLines(studentsFile, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            List<String> row = CsvUtil.parse(lines.get(i));
            try {
                if (row == null || row.size() != 6) throw new IllegalArgumentException();
                int year = Integer.parseInt(row.get(4));
                Student student = new Student(row.get(0), row.get(1), row.get(2),
                        row.get(3), year, row.get(5));
                StudentManager.validateDetails(student.getName(), student.getRollNumber(),
                        student.getDepartment(), year, student.getPhoneNumber());
                if (student.getId().trim().isEmpty()
                        || students.stream().anyMatch(existing ->
                                existing.getId().equals(student.getId())
                                || existing.getRollNumber().equalsIgnoreCase(
                                        student.getRollNumber()))) {
                    throw new IllegalArgumentException();
                }
                students.add(student);
            } catch (IllegalArgumentException ex) {
                System.err.println("Skipping invalid student row " + (i + 1)
                        + " in " + studentsFile + ".");
            }
        }
        return students;
    }

    public synchronized List<Attendance> loadAttendance() throws IOException {
        List<Attendance> records = new ArrayList<>();
        List<String> lines = Files.readAllLines(attendanceFile, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            List<String> row = CsvUtil.parse(lines.get(i));
            try {
                if (row == null || row.size() != 3) throw new IllegalArgumentException();
                LocalDateParser.requireNotFuture(row.get(1));
                boolean present;
                if ("Present".equalsIgnoreCase(row.get(2))) {
                    present = true;
                } else if ("Absent".equalsIgnoreCase(row.get(2))) {
                    present = false;
                } else {
                    throw new IllegalArgumentException();
                }
                Attendance record = new Attendance(row.get(0),
                        java.time.LocalDate.parse(row.get(1)), present);
                if (records.stream().anyMatch(existing ->
                        existing.getStudentId().equals(record.getStudentId())
                        && existing.getDate().equals(record.getDate()))) {
                    throw new IllegalArgumentException();
                }
                records.add(record);
            } catch (IllegalArgumentException ex) {
                System.err.println("Skipping invalid attendance row " + (i + 1)
                        + " in " + attendanceFile + ".");
            }
        }
        return records;
    }

    public synchronized void saveStudents(List<Student> students) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("id,name,rollNumber,department,year,phoneNumber");
        for (Student student : students) {
            lines.add(CsvUtil.join(student.getId(), student.getName(),
                    student.getRollNumber(), student.getDepartment(),
                    Integer.toString(student.getYear()), student.getPhoneNumber()));
        }
        replaceFile(studentsFile, lines);
    }

    public synchronized void saveAttendance(List<Attendance> records) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("studentId,date,status");
        for (Attendance record : records) {
            lines.add(CsvUtil.join(record.getStudentId(), record.getDate().toString(),
                    record.getStatus()));
        }
        replaceFile(attendanceFile, lines);
    }

    public synchronized String nextStudentId(List<Student> students) throws IOException {
        int next = 1;
        if (Files.exists(sequenceFile)) {
            try {
                next = Integer.parseInt(Files.readString(sequenceFile,
                        StandardCharsets.UTF_8).trim());
            } catch (NumberFormatException ex) {
                System.err.println("Student ID sequence file is invalid; rebuilding it.");
                next = 1;
            }
        }
        for (Student student : students) {
            String id = student.getId();
            if (id.matches("S\\d+")) {
                try {
                    next = Math.max(next, Integer.parseInt(id.substring(1)) + 1);
                } catch (NumberFormatException ex) {
                    System.err.println("Ignoring out-of-range student ID: " + id);
                }
            }
        }
        replaceFile(sequenceFile, java.util.Collections.singletonList(
                Integer.toString(next + 1)));
        return String.format(java.util.Locale.ROOT, "S%04d", next);
    }

    private void ensureFile(Path file, String header) throws IOException {
        if (!Files.exists(file) || Files.size(file) == 0) {
            Files.write(file, java.util.Collections.singletonList(header),
                    StandardCharsets.UTF_8);
        }
    }

    private void replaceFile(Path destination, List<String> lines) throws IOException {
        Path temporary = Files.createTempFile(dataDirectory, destination.getFileName().toString(),
                ".tmp");
        try {
            Files.write(temporary, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
