import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class AttendanceManager {
    private final FileManager fileManager;
    private final StudentManager studentManager;
    private final List<Attendance> records = new ArrayList<>();

    public AttendanceManager(FileManager fileManager, StudentManager studentManager)
            throws IOException {
        this.fileManager = fileManager;
        this.studentManager = studentManager;
        for (Attendance record : fileManager.loadAttendance()) {
            if (studentManager.findById(record.getStudentId()) == null) {
                System.err.println("Skipping attendance for unknown student "
                        + record.getStudentId() + ".");
            } else {
                records.add(record);
            }
        }
    }

    public synchronized Attendance mark(String studentId, LocalDate date, boolean present)
            throws IOException {
        requireValidDate(date);
        if (studentManager.findById(studentId) == null) {
            throw new IllegalArgumentException("Student ID was not found.");
        }
        if (find(studentId, date) != null) {
            throw new IllegalStateException(
                    "Attendance is already recorded for this student on that date.");
        }
        Attendance record = new Attendance(studentId, date, present);
        List<Attendance> replacement = new ArrayList<>(records);
        replacement.add(record);
        fileManager.saveAttendance(replacement);
        records.add(record);
        return record;
    }

    public synchronized boolean correct(String studentId, LocalDate date, boolean present)
            throws IOException {
        requireValidDate(date);
        Attendance existing = find(studentId, date);
        if (existing == null) return false;
        List<Attendance> replacement = new ArrayList<>();
        for (Attendance record : records) {
            replacement.add(new Attendance(record.getStudentId(), record.getDate(),
                    record == existing ? present : record.isPresent()));
        }
        fileManager.saveAttendance(replacement);
        existing.setPresent(present);
        return true;
    }

    public synchronized boolean deleteForStudent(String studentId) throws IOException {
        List<Attendance> replacement = new ArrayList<>();
        for (Attendance record : records) {
            if (!record.getStudentId().equalsIgnoreCase(studentId)) replacement.add(record);
        }
        if (replacement.size() == records.size()) return false;
        fileManager.saveAttendance(replacement);
        records.clear();
        records.addAll(replacement);
        return true;
    }

    public synchronized List<Attendance> getAllRecords() {
        return Collections.unmodifiableList(new ArrayList<>(records));
    }

    public synchronized List<Attendance> getRecords(String studentId, LocalDate date) {
        List<Attendance> result = new ArrayList<>();
        for (Attendance record : records) {
            if ((studentId == null || record.getStudentId().equalsIgnoreCase(studentId))
                    && (date == null || record.getDate().equals(date))) {
                result.add(record);
            }
        }
        result.sort(Comparator.comparing(Attendance::getDate).reversed()
                .thenComparing(Attendance::getStudentId));
        return result;
    }

    public synchronized List<Attendance> getRecordsForStudent(String studentId) {
        return getRecords(studentId, null);
    }

    private Attendance find(String studentId, LocalDate date) {
        for (Attendance record : records) {
            if (record.getStudentId().equalsIgnoreCase(studentId)
                    && record.getDate().equals(date)) return record;
        }
        return null;
    }

    private void requireValidDate(LocalDate date) {
        if (date == null || date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Attendance date cannot be in the future.");
        }
    }
}
