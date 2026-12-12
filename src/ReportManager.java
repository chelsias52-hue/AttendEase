import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ReportManager {
    public static final double MINIMUM_ATTENDANCE_PERCENTAGE = 75.0;

    private final StudentManager studentManager;
    private final AttendanceManager attendanceManager;

    public ReportManager(StudentManager studentManager, AttendanceManager attendanceManager) {
        this.studentManager = studentManager;
        this.attendanceManager = attendanceManager;
    }

    public AttendanceSummary getSummary(String studentId) {
        int present = 0;
        int absent = 0;
        for (Attendance record : attendanceManager.getRecordsForStudent(studentId)) {
            if (record.isPresent()) present++;
            else absent++;
        }
        return new AttendanceSummary(present, absent);
    }

    public List<StudentAttendance> getStudentAttendance() {
        List<StudentAttendance> result = new ArrayList<>();
        for (Student student : studentManager.getAllStudents()) {
            result.add(new StudentAttendance(student, getSummary(student.getId())));
        }
        return result;
    }

    public List<StudentAttendance> getShortageReport() {
        List<StudentAttendance> result = new ArrayList<>();
        for (StudentAttendance item : getStudentAttendance()) {
            if (item.getSummary().getTotalDays() > 0
                    && item.getSummary().getPercentage() < MINIMUM_ATTENDANCE_PERCENTAGE) {
                result.add(item);
            }
        }
        result.sort(Comparator.comparingDouble(
                item -> item.getSummary().getPercentage()));
        return result;
    }

    public static class AttendanceSummary {
        private final int presentDays;
        private final int absentDays;

        public AttendanceSummary(int presentDays, int absentDays) {
            this.presentDays = presentDays;
            this.absentDays = absentDays;
        }

        public int getPresentDays() { return presentDays; }
        public int getAbsentDays() { return absentDays; }
        public int getTotalDays() { return presentDays + absentDays; }
        public double getPercentage() {
            return getTotalDays() == 0 ? 0.0 : presentDays * 100.0 / getTotalDays();
        }
        public boolean isEligible() {
            return getTotalDays() > 0
                    && getPercentage() >= MINIMUM_ATTENDANCE_PERCENTAGE;
        }
    }

    public static class StudentAttendance {
        private final Student student;
        private final AttendanceSummary summary;

        public StudentAttendance(Student student, AttendanceSummary summary) {
            this.student = student;
            this.summary = summary;
        }

        public Student getStudent() { return student; }
        public AttendanceSummary getSummary() { return summary; }
    }
}
