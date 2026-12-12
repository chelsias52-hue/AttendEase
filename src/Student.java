public class Student {
    private final String id;
    private String name;
    private String rollNumber;
    private String department;
    private int year;
    private String phoneNumber;

    public Student(String id, String name, String rollNumber, String department,
            int year, String phoneNumber) {
        this.id = id;
        this.name = name;
        this.rollNumber = rollNumber;
        this.department = department;
        this.year = year;
        this.phoneNumber = phoneNumber;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getRollNumber() { return rollNumber; }
    public String getDepartment() { return department; }
    public int getYear() { return year; }
    public String getPhoneNumber() { return phoneNumber; }

    public void updateDetails(String name, String rollNumber, String department,
            int year, String phoneNumber) {
        this.name = name;
        this.rollNumber = rollNumber;
        this.department = department;
        this.year = year;
        this.phoneNumber = phoneNumber;
    }
}
