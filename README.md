# AttendEase

AttendEase is a beginner-friendly student attendance manager built with Core Java and a local HTML/CSS/JavaScript dashboard. It uses only the JDK; no database, web framework, or third-party Java library is required.

## Requirements

- JDK 11 or newer
- PowerShell (commands below use Windows paths)

## Compile and run

Run these commands from the AttendEase project folder:

```powershell
New-Item -ItemType Directory -Force out | Out-Null
javac --release 11 --add-modules jdk.httpserver -encoding UTF-8 -d out src\*.java
if ($LASTEXITCODE -eq 0) { java --add-modules jdk.httpserver -cp out Main }
```

The console menu starts in the terminal, and the live dashboard is available at **http://localhost:8080** while AttendEase is running. The server binds to both IPv4 (`127.0.0.1`) and IPv6 (`::1`) loopback addresses, so `localhost` works with either Windows address preference without exposing the dashboard on the network. Choose **10. Dashboard** in the menu to display the URL and current totals. Choose **11. Exit** to stop the server and release both listeners. If port 8080 is already in use, AttendEase reports that clearly; close the other application and start AttendEase again.

## Console menu

1. Register a student (the application assigns a unique ID)
2. View all students
3. Search by student ID, name, or roll number
4. Mark daily attendance, or correct an existing mark
5. View records by student and/or date; optionally correct a record
6. Calculate present/absent days, percentage, and eligibility
7. View students below the 75% attendance threshold
8. Update student details
9. Delete a student and their attendance records
10. Display dashboard URL and live totals
11. Exit

Student year must be from 1 to 6, phone numbers must contain 7–15 digits (with an optional leading `+`), dates must use `YYYY-MM-DD`, and future attendance dates are rejected. Each student can have at most one attendance record per date. A student with no recorded days is shown as having no attendance recorded.

## Dashboard and API

The dashboard fetches live data from the Java application every three seconds. It shows student attendance, recent records, overall totals, and students below 75%. Updates made in the console are available to the dashboard without restarting the application.

| Endpoint | Response |
| --- | --- |
| `GET /api/dashboard` | Summary totals, students and their attendance summaries, recent records, and shortage report |
| `GET /api/students` | Student list with attendance summaries |
| `GET /api/attendance` | Attendance records; optional `studentId` and `date=YYYY-MM-DD` filters |
| `GET /api/reports/shortages` | Students below 75%, sorted from lowest attendance percentage |

The server serves the dashboard files locally at `/`, `/style.css`, and `/script.js`. API errors are returned as JSON with an appropriate HTTP status.

## Data storage

On startup, AttendEase creates a `data` folder containing `students.csv`, `attendance.csv`, and `student-sequence.txt`. The CSV files are UTF-8 and are saved after each change. The files are loaded at the next startup. Invalid rows are reported and skipped so valid data can still be used. Keep the data folder alongside the application when moving or backing up AttendEase.

The data files are local application data and should not be published if they contain real student contact information.

## Run the integration tests

The test harness uses temporary folders and an ephemeral local HTTP port; it does not change the application's `data` files.

```powershell
New-Item -ItemType Directory -Force out | Out-Null
javac --release 11 --add-modules jdk.httpserver -encoding UTF-8 -d out src\*.java test\AttendEaseTest.java
if ($LASTEXITCODE -eq 0) { java --add-modules jdk.httpserver -cp out AttendEaseTest }
```

The integration checks cover student validation and lifecycle, attendance marking and correction, duplicate/future-date rejection, percentage and shortage calculations, CSV persistence and malformed-row recovery, empty API results, dashboard updates after live data changes, IPv4/IPv6 loopback access, occupied-port rejection, and graceful listener shutdown.
