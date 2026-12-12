(function () {
  "use strict";

  const $ = (selector) => document.querySelector(selector);
  const escapeHtml = (value) => String(value == null ? "" : value)
    .replace(/[&<>"']/g, (character) => ({
      "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[character]);
  const percentage = (value) => `${Number(value || 0).toFixed(1)}%`;
  const emptyRow = (columns, text) =>
    `<tr><td class="empty-state" colspan="${columns}">${escapeHtml(text)}</td></tr>`;

  function renderStudents(students) {
    const body = $("#student-rows");
    if (!students.length) {
      body.innerHTML = emptyRow(5, "No students registered yet.");
      return;
    }
    body.innerHTML = students.map((student) => {
      const rate = Math.max(0, Math.min(100, Number(student.percentage || 0)));
      const initials = escapeHtml(String(student.name || "?").trim().charAt(0).toUpperCase());
      return `<tr>
        <td><div class="student-cell"><span class="avatar">${initials}</span><span>
          <span class="student-name">${escapeHtml(student.name)}</span>
          <span class="student-id">${escapeHtml(student.id)}</span>
        </span></div></td>
        <td>${escapeHtml(student.rollNumber)}</td>
        <td>${escapeHtml(student.department)} · Year ${escapeHtml(student.year)}</td>
        <td>${escapeHtml(student.presentDays)} present / ${escapeHtml(student.totalDays)} days</td>
        <td><div class="progress-wrap"><span class="progress-track"><span class="progress-fill ${rate < 75 ? "low" : ""}" style="display:block;width:${rate}%"></span></span><span class="rate">${percentage(rate)}</span></div></td>
      </tr>`;
    }).join("");
  }

  function renderAttendance(records) {
    const body = $("#recent-rows");
    if (!records.length) {
      body.innerHTML = emptyRow(3, "No attendance has been recorded yet.");
      return;
    }
    body.innerHTML = records.map((record) => {
      const present = record.status === "Present";
      return `<tr>
        <td><div class="student-cell"><span class="avatar">${escapeHtml(String(record.studentName || "?").charAt(0).toUpperCase())}</span><span><span class="student-name">${escapeHtml(record.studentName)}</span><span class="student-id">${escapeHtml(record.studentId)}</span></span></div></td>
        <td>${escapeHtml(record.date)}</td>
        <td><span class="status-pill ${present ? "present" : "absent"}">${escapeHtml(record.status)}</span></td>
      </tr>`;
    }).join("");
  }

  function renderShortages(students) {
    const body = $("#shortage-rows");
    if (!students.length) {
      body.innerHTML = emptyRow(5, "No students are below the 75% requirement.");
      return;
    }
    body.innerHTML = students.map((student) => {
      const rate = Math.max(0, Math.min(100, Number(student.percentage || 0)));
      return `<tr>
        <td><div class="student-cell"><span class="avatar">${escapeHtml(String(student.name || "?").charAt(0).toUpperCase())}</span><span><span class="student-name">${escapeHtml(student.name)}</span><span class="student-id">${escapeHtml(student.studentId)} · ${escapeHtml(student.rollNumber)}</span></span></div></td>
        <td>${escapeHtml(student.totalDays)}</td>
        <td>${escapeHtml(student.presentDays)}</td>
        <td>${escapeHtml(student.absentDays)}</td>
        <td><div class="progress-wrap"><span class="progress-track"><span class="progress-fill low" style="display:block;width:${rate}%"></span></span><span class="rate">${percentage(rate)}</span></div></td>
      </tr>`;
    }).join("");
  }

  async function refreshDashboard() {
    try {
      const response = await fetch("/api/dashboard", { cache: "no-store" });
      if (!response.ok) throw new Error(`Dashboard API returned ${response.status}`);
      const data = await response.json();
      const students = Array.isArray(data.students) ? data.students : [];
      const recent = Array.isArray(data.recentAttendance) ? data.recentAttendance : [];
      const shortages = Array.isArray(data.shortageReport) ? data.shortageReport : [];
      const overall = Math.max(0, Math.min(100, Number(data.overallAttendancePercentage || 0)));

      $("#total-students").textContent = data.totalStudents ?? students.length;
      $("#present-records").textContent = data.totalPresentRecords ?? 0;
      $("#absent-records").textContent = data.totalAbsentRecords ?? 0;
      $("#overall-percentage").textContent = percentage(overall);
      $("#overall-progress").style.width = `${overall}%`;
      $("#last-updated").textContent = `Updated ${new Date().toLocaleTimeString()}`;
      $("#error-banner").hidden = true;
      renderStudents(students);
      renderAttendance(recent);
      renderShortages(shortages);
    } catch (error) {
      console.error("Could not refresh the AttendEase dashboard:", error);
      $("#error-banner").hidden = false;
      $("#last-updated").textContent = "Connection unavailable";
    }
  }

  document.querySelectorAll(".nav-link").forEach((link) => {
    link.addEventListener("click", () => {
      document.querySelectorAll(".nav-link").forEach((item) => item.classList.remove("active"));
      link.classList.add("active");
      $("#current-page").textContent = link.textContent.trim();
      $("#sidebar").classList.remove("open");
    });
  });
  $("#menu-button").addEventListener("click", () => $("#sidebar").classList.toggle("open"));

  refreshDashboard();
  window.setInterval(refreshDashboard, 3000);
}());
