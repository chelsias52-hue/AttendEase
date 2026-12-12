import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class StudentManager {
    private final FileManager fileManager;
    private final List<Student> students;

    public StudentManager(FileManager fileManager) throws IOException {
        this.fileManager = fileManager;
        this.students = new ArrayList<>(fileManager.loadStudents());
    }

    public synchronized Student register(String name, String rollNumber, String department,
            int year, String phoneNumber) throws IOException {
        validateDetails(name, rollNumber, department, year, phoneNumber);
        ensureUniqueRollNumber(rollNumber, null);
        Student student = new Student(fileManager.nextStudentId(students), name.trim(),
                rollNumber.trim(), department.trim(), year, phoneNumber.trim());
        students.add(student);
        try {
            fileManager.saveStudents(students);
        } catch (IOException ex) {
            students.remove(student);
            throw ex;
        }
        return student;
    }

    public synchronized List<Student> getAllStudents() {
        return Collections.unmodifiableList(new ArrayList<>(students));
    }

    public synchronized Student findById(String id) {
        for (Student student : students) {
            if (student.getId().equalsIgnoreCase(id.trim())) return student;
        }
        return null;
    }

    public synchronized List<Student> search(String query) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<Student> matches = new ArrayList<>();
        for (Student student : students) {
            if (student.getId().toLowerCase(Locale.ROOT).contains(normalized)
                    || student.getName().toLowerCase(Locale.ROOT).contains(normalized)
                    || student.getRollNumber().toLowerCase(Locale.ROOT).contains(normalized)) {
                matches.add(student);
            }
        }
        return matches;
    }

    public synchronized boolean update(String id, String name, String rollNumber,
            String department, int year, String phoneNumber) throws IOException {
        Student student = findById(id);
        if (student == null) return false;
        validateDetails(name, rollNumber, department, year, phoneNumber);
        ensureUniqueRollNumber(rollNumber, student.getId());

        List<Student> replacement = new ArrayList<>();
        for (Student current : students) {
            if (current == student) {
                replacement.add(new Student(current.getId(), name.trim(), rollNumber.trim(),
                        department.trim(), year, phoneNumber.trim()));
            } else {
                replacement.add(current);
            }
        }
        fileManager.saveStudents(replacement);
        student.updateDetails(name.trim(), rollNumber.trim(), department.trim(),
                year, phoneNumber.trim());
        return true;
    }

    public synchronized boolean delete(String id) throws IOException {
        Student student = findById(id);
        if (student == null) return false;
        List<Student> replacement = new ArrayList<>(students);
        replacement.remove(student);
        fileManager.saveStudents(replacement);
        students.remove(student);
        return true;
    }

    private void ensureUniqueRollNumber(String rollNumber, String ignoredId) {
        for (Student student : students) {
            if (!student.getId().equals(ignoredId)
                    && student.getRollNumber().equalsIgnoreCase(rollNumber.trim())) {
                throw new IllegalArgumentException("That roll number is already registered.");
            }
        }
    }

    public static void validateDetails(String name, String rollNumber, String department,
            int year, String phoneNumber) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name is required.");
        }
        if (rollNumber == null || rollNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Roll number is required.");
        }
        if (department == null || department.trim().isEmpty()) {
            throw new IllegalArgumentException("Department is required.");
        }
        if (year < 1 || year > 6) {
            throw new IllegalArgumentException("Year must be between 1 and 6.");
        }
        if (phoneNumber == null || !phoneNumber.trim().matches("\\+?[0-9]{7,15}")) {
            throw new IllegalArgumentException(
                    "Phone number must contain 7 to 15 digits (an optional leading + is allowed).");
        }
    }
}
