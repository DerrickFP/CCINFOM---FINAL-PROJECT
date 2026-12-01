import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class AwardModule {

    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 3: AWARD MANAGEMENT ---");
            System.out.println("  [1] Grant New Award (Create)");
            System.out.println("  [2] Search / View Awards (Read)");
            System.out.println("  [3] Update Award Details (Update)");
            System.out.println("  [4] Complete or Cancel Award (Status Change)");
            System.out.println("  [5] Delete Erroneous Award (Delete)");
            System.out.println("  [6] Report 3: Approved Awards by Program and Status");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-6): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1" -> createAward(scanner);
                case "2" -> searchAndViewAwards(scanner);
                case "3" -> updateAward(scanner);
                case "4" -> changeAwardStatus(scanner);
                case "5" -> deleteAward(scanner);
                case "6" -> generateReport3(scanner);
                case "0" -> inModule = false;
                default -> System.out.println("[!] Invalid choice. Please enter a number from 0 to 6.");
            }
        }
    }

    // =========================================================================
    // 1. CREATE: Grant New Award
    // =========================================================================
    private static void createAward(Scanner scanner) {
        System.out.println("\n=== GRANT NEW AWARD ===");

        try (Connection conn = DatabaseConnection.getConnection()) {
            // Check available scholars and active programs first
            List<String> validStudnos = new ArrayList<>();
            System.out.println("\nAvailable Scholars:");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT studno, fullname, collcode, course FROM scholar ORDER BY fullname, studno");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String studno = rs.getString("studno");
                    validStudnos.add(studno);
                    System.out.printf("  %-12s | %-28s | %s (%s)%n",
                            studno, rs.getString("fullname"), rs.getString("collcode"), rs.getString("course"));
                }
            }

            List<String> activeProgcodes = new ArrayList<>();
            System.out.println("\nActive Scholarship Programs:");
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT p.progcode, p.progname, a.agenname, p.level, p.progtype " +
                            "FROM program p JOIN agency a ON p.agencode = a.agencode " +
                            "WHERE p.active = 1 ORDER BY p.progname, p.progcode");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String progcode = rs.getString("progcode");
                    activeProgcodes.add(progcode);
                    System.out.printf("  %-12s | %-30s | Agency: %-15s | Level: %-13s | Model: %s%n",
                            progcode, rs.getString("progname"), rs.getString("agenname"),
                            rs.getString("level"), rs.getString("progtype"));
                }
            }

            if (validStudnos.isEmpty() || activeProgcodes.isEmpty()) {
                System.out.println("[!] Cannot grant award: at least one scholar and one active program must exist.");
                return;
            }

            String awardno = promptRequiredText(scanner, "\nEnter new Award Reference (AWARDNO, max 16 chars): ", 16);
            String studno = promptRequiredText(scanner, "Enter Student Number (STUDNO): ", 12);
            if (!validStudnos.contains(studno)) {
                System.out.println("[!] Student number not found in registered scholars.");
                return;
            }

            String progcode = promptRequiredText(scanner, "Enter Active Program Code (PROGCODE): ", 12);
            if (!activeProgcodes.contains(progcode)) {
                System.out.println("[!] Program code either does not exist or is inactive (active = 0).");
                return;
            }

            LocalDate awarddt = promptDate(scanner, "Enter Approval Date (YYYY-MM-DD): ");
            LocalDate startdt = promptDate(scanner, "Enter Coverage Start Date (YYYY-MM-DD): ");
            LocalDate enddt = promptDate(scanner, "Enter Coverage End Date (YYYY-MM-DD): ");
            BigDecimal approved = promptPositiveAmount(scanner, "Enter Approved Ceiling in Pesos: ");

            System.out.print("Enter Optional Remarks (leave blank for none): ");
            String remarks = scanner.nextLine().trim();
            if (remarks.length() > 255) {
                System.out.println("[!] Remarks cannot exceed 255 characters.");
                return;
            }

            // Date rules validation
            if (awarddt.isAfter(LocalDate.now())) {
                System.out.println("[!] Approval date cannot be in the future.");
                return;
            }
            if (startdt.isAfter(enddt)) {
                System.out.println("[!] Coverage start date cannot be after end date.");
                return;
            }
            if (awarddt.isAfter(enddt)) {
                System.out.println("[!] Approval date cannot be after coverage end date.");
                return;
            }

            conn.setAutoCommit(false);
            try {
                // Verify scholar registration date
                LocalDate regdate = null;
                try (PreparedStatement ps = conn.prepareStatement("SELECT regdate FROM scholar WHERE studno = ?")) {
                    ps.setString(1, studno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) regdate = rs.getDate("regdate").toLocalDate();
                    }
                }
                if (regdate == null || awarddt.isBefore(regdate)) {
                    conn.rollback();
                    System.out.println("[!] Approval date (" + awarddt + ") cannot precede scholar registration (" + regdate + ").");
                    return;
                }

                // Check duplicate awardno
                try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM award WHERE awardno = ?")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            conn.rollback();
                            System.out.println("[!] Award reference '" + awardno + "' already exists.");
                            return;
                        }
                    }
                }

                // Check duplicate (studno, progcode, startdt, enddt)
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT 1 FROM award WHERE studno = ? AND progcode = ? AND startdt = ? AND enddt = ?")) {
                    ps.setString(1, studno);
                    ps.setString(2, progcode);
                    ps.setDate(3, Date.valueOf(startdt));
                    ps.setDate(4, Date.valueOf(enddt));
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            conn.rollback();
                            System.out.println("[!] Duplicate award: this scholar already has an award for this program and exact coverage period.");
                            return;
                        }
                    }
                }

                String insertSql = "INSERT INTO award (awardno, studno, progcode, awarddt, startdt, enddt, approved, status, remarks, revno) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, 'Active', ?, 1)";
                try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                    ps.setString(1, awardno);
                    ps.setString(2, studno);
                    ps.setString(3, progcode);
                    ps.setDate(4, Date.valueOf(awarddt));
                    ps.setDate(5, Date.valueOf(startdt));
                    ps.setDate(6, Date.valueOf(enddt));
                    ps.setBigDecimal(7, approved);
                    if (remarks.isEmpty()) {
                        ps.setNull(8, Types.VARCHAR);
                    } else {
                        ps.setString(8, remarks);
                    }
                    ps.executeUpdate();
                }

                conn.commit();
                System.out.println("[OK] Award " + awardno + " granted successfully (Status: Active, Rev: 1).");
            } catch (SQLException ex) {
                conn.rollback();
                System.out.println("[!] Failed to grant award: " + ex.getMessage());
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.out.println("[!] Database error: " + e.getMessage());
        }
    }

    // =========================================================================
    // 2. READ: Search & View Awards + Linked Expenses and Releases
    // =========================================================================
    private static void searchAndViewAwards(Scanner scanner) {
        System.out.println("\n=== SEARCH / VIEW AWARDS ===");
        System.out.println("Leave any filter blank to skip that restriction.");

        System.out.print("Award Reference (AWARDNO, or leave blank to search by other filters): ");
        String awardnoFilter = scanner.nextLine().trim();

        if (!awardnoFilter.isEmpty()) {
            try (Connection conn = DatabaseConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM award WHERE awardno = ?")) {
                ps.setString(1, awardnoFilter);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        viewAwardDetails(conn, awardnoFilter);
                        return;
                    }
                }
            } catch (SQLException e) {
                System.out.println("[!] Lookup failed: " + e.getMessage());
                return;
            }
            System.out.println("No exact match for '" + awardnoFilter + "'. Continuing with partial/filtered search...");
        }

        System.out.print("Student Number or Name (or press enter for no filter): ");
        String studentFilter = scanner.nextLine().trim();

        System.out.print("Program Code or Name (or press enter for no filter): ");
        String programFilter = scanner.nextLine().trim();

        System.out.print("Agency Code or Name (or press enter for no filter): ");
        String agencyFilter = scanner.nextLine().trim();

        System.out.println("Current State: [1] Active  [2] Completed  [3] Cancelled  [Enter] All");
        System.out.print("Choose state: ");
        String statusChoice = scanner.nextLine().trim();
        String statusFilter = switch (statusChoice) {
            case "1" -> "Active";
            case "2" -> "Completed";
            case "3" -> "Cancelled";
            default -> "";
        };

        LocalDate appFrom = promptOptionalDate(scanner, "Approval Date From (YYYY-MM-DD, or blank): ");
        LocalDate appTo = promptOptionalDate(scanner, "Approval Date To   (YYYY-MM-DD, or blank): ");
        LocalDate covFrom = promptOptionalDate(scanner, "Coverage Active From (YYYY-MM-DD, or blank): ");
        LocalDate covTo = promptOptionalDate(scanner, "Coverage Active To   (YYYY-MM-DD, or blank): ");

        StringBuilder sql = new StringBuilder(
                "SELECT a.awardno, a.studno, s.fullname, a.progcode, p.progname, ag.agenname, " +
                        "a.awarddt, a.startdt, a.enddt, a.approved, a.status, a.remarks, a.revno " +
                        "FROM award a " +
                        "JOIN scholar s ON a.studno = s.studno " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "JOIN agency ag ON p.agencode = ag.agencode " +
                        "WHERE 1=1 "
        );
        List<Object> params = new ArrayList<>();

        if (!awardnoFilter.isEmpty()) {
            sql.append("AND a.awardno LIKE ? ");
            params.add("%" + awardnoFilter + "%");
        }
        if (!studentFilter.isEmpty()) {
            sql.append("AND (a.studno LIKE ? OR s.fullname LIKE ?) ");
            params.add("%" + studentFilter + "%");
            params.add("%" + studentFilter + "%");
        }
        if (!programFilter.isEmpty()) {
            sql.append("AND (a.progcode LIKE ? OR p.progname LIKE ?) ");
            params.add("%" + programFilter + "%");
            params.add("%" + programFilter + "%");
        }
        if (!agencyFilter.isEmpty()) {
            sql.append("AND (p.agencode LIKE ? OR ag.agenname LIKE ?) ");
            params.add("%" + agencyFilter + "%");
            params.add("%" + agencyFilter + "%");
        }
        if (!statusFilter.isEmpty()) {
            sql.append("AND a.status = ? ");
            params.add(statusFilter);
        }
        if (appFrom != null) {
            sql.append("AND a.awarddt >= ? ");
            params.add(Date.valueOf(appFrom));
        }
        if (appTo != null) {
            sql.append("AND a.awarddt <= ? ");
            params.add(Date.valueOf(appTo));
        }
        if (covFrom != null) {
            sql.append("AND a.enddt >= ? ");
            params.add(Date.valueOf(covFrom));
        }
        if (covTo != null) {
            sql.append("AND a.startdt <= ? ");
            params.add(Date.valueOf(covTo));
        }

        sql.append("ORDER BY a.awarddt DESC, a.awardno ASC");

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }

            List<String> matchedAwardnos = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("\n---------------------------------------------------------------------------------------------------------------");
                System.out.printf("%-14s | %-12s %-22s | %-10s | %-10s | %-21s | %12s | %-9s%n",
                        "AWARDNO", "STUDNO", "SCHOLAR", "PROGCODE", "APPROVED_DT", "COVERAGE", "CEILING", "STATUS");
                System.out.println("---------------------------------------------------------------------------------------------------------------");

                while (rs.next()) {
                    String awardno = rs.getString("awardno");
                    matchedAwardnos.add(awardno);
                    String coverage = rs.getDate("startdt") + ".." + rs.getDate("enddt");
                    System.out.printf("%-14s | %-12s %-22s | %-10s | %-10s | %-21s | %12.2f | %-9s%n",
                            awardno,
                            rs.getString("studno"),
                            truncate(rs.getString("fullname"), 22),
                            rs.getString("progcode"),
                            rs.getDate("awarddt"),
                            coverage,
                            rs.getBigDecimal("approved"),
                            rs.getString("status"));
                }
            }

            if (matchedAwardnos.isEmpty()) {
                System.out.println("No awards matched your search criteria.");
                return;
            }

            System.out.print("\nEnter an AWARDNO from above to inspect full details, expenses & releases (or press Enter to return): ");
            String selected = scanner.nextLine().trim();
            if (!selected.isEmpty()) {
                viewAwardDetails(conn, selected);
            }
        } catch (SQLException e) {
            System.out.println("[!] Search failed: " + e.getMessage());
        }
    }

    private static void viewAwardDetails(Connection conn, String awardno) throws SQLException {
        String headerSql =
                "SELECT a.*, s.fullname, p.progname, p.progtype, ag.agenname " +
                        "FROM award a " +
                        "JOIN scholar s ON a.studno = s.studno " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "JOIN agency ag ON p.agencode = ag.agencode " +
                        "WHERE a.awardno = ?";

        try (PreparedStatement ps = conn.prepareStatement(headerSql)) {
            ps.setString(1, awardno);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("[!] Award '" + awardno + "' not found.");
                    return;
                }
                System.out.println("\n==================== AWARD DETAILS ====================");
                System.out.println("Award Ref   : " + rs.getString("awardno") + " (Rev " + rs.getInt("revno") + ")");
                System.out.println("Scholar     : " + rs.getString("studno") + " - " + rs.getString("fullname"));
                System.out.println("Program     : " + rs.getString("progcode") + " - " + rs.getString("progname")
                        + " [" + rs.getString("progtype") + "] (" + rs.getString("agenname") + ")");
                System.out.println("Approval Dt : " + rs.getDate("awarddt"));
                System.out.println("Coverage    : " + rs.getDate("startdt") + " to " + rs.getDate("enddt"));
                System.out.printf ("Ceiling     : PHP %,.2f%n", rs.getBigDecimal("approved"));
                System.out.println("Status      : " + rs.getString("status"));
                System.out.println("Remarks     : " + (rs.getString("remarks") == null ? "(none)" : rs.getString("remarks")));
            }
        }

        // Linked Study Expenses
        System.out.println("\n--- Approved Study Expenses (STUDYCOST) ---");
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT costno, costdate, costtype, costdesc, doctype, docref, amount FROM studycost WHERE awardno = ? ORDER BY costdate, costno")) {
            ps.setString(1, awardno);
            try (ResultSet rs = ps.executeQuery()) {
                boolean any = false;
                while (rs.next()) {
                    any = true;
                    System.out.printf("  %-12s | %s | %-9s | %-25s | %s (%s) | PHP %,.2f%n",
                            rs.getString("costno"), rs.getDate("costdate"), rs.getString("costtype"),
                            truncate(rs.getString("costdesc"), 25), rs.getString("doctype"),
                            rs.getString("docref"), rs.getBigDecimal("amount"));
                }
                if (!any) System.out.println("  (No approved study expenses recorded)");
            }
        }

        // Linked Releases
        System.out.println("\n--- Actual Monetary Releases (DISBURSE) ---");
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT payseq, paydate, payref, paymode, payee, amount FROM disburse WHERE awardno = ? ORDER BY payseq")) {
            ps.setString(1, awardno);
            try (ResultSet rs = ps.executeQuery()) {
                boolean any = false;
                while (rs.next()) {
                    any = true;
                    System.out.printf("  Seq #%-3d | %s | Ref: %-15s | %-5s | Payee: %-20s | PHP %,.2f%n",
                            rs.getInt("payseq"), rs.getDate("paydate"), rs.getString("payref"),
                            rs.getString("paymode"), truncate(rs.getString("payee"), 20), rs.getBigDecimal("amount"));
                }
                if (!any) System.out.println("  (No releases recorded)");
            }
        }
    }

    // =========================================================================
    // 3. UPDATE: Edit Award (with Dependency Guards & REVNO Optimistic Lock)
    // =========================================================================
    private static void updateAward(Scanner scanner) {
        System.out.println("\n=== UPDATE AWARD DETAILS ===");
        System.out.print("Enter Award Reference (AWARDNO) to edit: ");
        String awardno = scanner.nextLine().trim();

        try (Connection conn = DatabaseConnection.getConnection()) {
            String currentStudno, currentProgcode, currentStatus, currentRemarks;
            LocalDate currentAwarddt, currentStartdt, currentEnddt;
            BigDecimal currentApproved;
            int loadedRevno;

            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM award WHERE awardno = ?")) {
                ps.setString(1, awardno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Award '" + awardno + "' not found.");
                        return;
                    }
                    currentStudno = rs.getString("studno");
                    currentProgcode = rs.getString("progcode");
                    currentAwarddt = rs.getDate("awarddt").toLocalDate();
                    currentStartdt = rs.getDate("startdt").toLocalDate();
                    currentEnddt = rs.getDate("enddt").toLocalDate();
                    currentApproved = rs.getBigDecimal("approved");
                    currentStatus = rs.getString("status");
                    currentRemarks = rs.getString("remarks");
                    loadedRevno = rs.getInt("revno");
                }
            }

            if (!"Active".equals(currentStatus)) {
                System.out.println("[!] Award is currently '" + currentStatus + "'. Ordinary edits are restricted to 'Active' awards.");
                return;
            }

            boolean hasDependencies = hasDependentActivity(conn, awardno);

            System.out.println("\nLoaded Award " + awardno + " (Rev " + loadedRevno + ") — press Enter to keep current value:");
            String newStudno = currentStudno;
            String newProgcode = currentProgcode;

            if (hasDependencies) {
                System.out.println("  Student (locked — expenses/releases exist): " + currentStudno);
                System.out.println("  Program (locked — expenses/releases exist): " + currentProgcode);
            } else {
                System.out.print("  Student Number [" + currentStudno + "]: ");
                String inStud = scanner.nextLine().trim();
                if (!inStud.isEmpty()) newStudno = inStud;

                System.out.print("  Program Code   [" + currentProgcode + "]: ");
                String inProg = scanner.nextLine().trim();
                if (!inProg.isEmpty()) newProgcode = inProg;
            }

            LocalDate newAwarddt = promptDateWithDefault(scanner, "  Approval Date [" + currentAwarddt + "]: ", currentAwarddt);
            LocalDate newStartdt = promptDateWithDefault(scanner, "  Start Date    [" + currentStartdt + "]: ", currentStartdt);
            LocalDate newEnddt = promptDateWithDefault(scanner, "  End Date      [" + currentEnddt + "]: ", currentEnddt);
            BigDecimal newApproved = promptAmountWithDefault(scanner, "  Approved Ceiling [" + currentApproved + "]: ", currentApproved);

            System.out.print("  Remarks [" + (currentRemarks == null ? "" : currentRemarks) + "] (type '-' to clear): ");
            String inRemarks = scanner.nextLine().trim();
            String newRemarks = inRemarks.isEmpty() ? currentRemarks : ("-".equals(inRemarks) ? null : inRemarks);

            // Basic date rules
            if (newAwarddt.isAfter(LocalDate.now()) || newStartdt.isAfter(newEnddt) || newAwarddt.isAfter(newEnddt)) {
                System.out.println("[!] Invalid date chronology (check future dates, start <= end, and approval <= end).");
                return;
            }

            conn.setAutoCommit(false);
            try {
                // Re-verify scholar registration date & program active state if changed
                try (PreparedStatement ps = conn.prepareStatement("SELECT regdate FROM scholar WHERE studno = ?")) {
                    ps.setString(1, newStudno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            System.out.println("[!] Scholar '" + newStudno + "' does not exist.");
                            return;
                        }
                        if (newAwarddt.isBefore(rs.getDate("regdate").toLocalDate())) {
                            conn.rollback();
                            System.out.println("[!] Approval date cannot precede scholar registration date.");
                            return;
                        }
                    }
                }

                if (!newProgcode.equals(currentProgcode)) {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT active FROM program WHERE progcode = ?")) {
                        ps.setString(1, newProgcode);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next() || rs.getInt("active") != 1) {
                                conn.rollback();
                                System.out.println("[!] New program does not exist or is inactive.");
                                return;
                            }
                        }
                    }
                }

                // Check saved studycost dates against revised coverage
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT MIN(costdate) AS min_dt, MAX(costdate) AS max_dt, COALESCE(SUM(amount), 0) AS total_cost " +
                                "FROM studycost WHERE awardno = ?")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            Date minDt = rs.getDate("min_dt");
                            Date maxDt = rs.getDate("max_dt");
                            BigDecimal totalCost = rs.getBigDecimal("total_cost");
                            if (minDt != null && (minDt.toLocalDate().isBefore(newStartdt) || maxDt.toLocalDate().isAfter(newEnddt))) {
                                conn.rollback();
                                System.out.println("[!] Coverage dates cannot exclude existing approved study expenses (" + minDt + " to " + maxDt + ").");
                                return;
                            }
                            if (newApproved.compareTo(totalCost) < 0) {
                                conn.rollback();
                                System.out.printf("[!] Revised ceiling (%.2f) cannot be less than total approved expenses (%.2f).%n", newApproved, totalCost);
                                return;
                            }
                        }
                    }
                }

                // Check saved disbursements against revised ceiling & approval date
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT MIN(paydate) AS min_pay, COALESCE(SUM(amount), 0) AS total_paid FROM disburse WHERE awardno = ?")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            Date minPay = rs.getDate("min_pay");
                            BigDecimal totalPaid = rs.getBigDecimal("total_paid");
                            if (minPay != null && minPay.toLocalDate().isBefore(newAwarddt)) {
                                conn.rollback();
                                System.out.println("[!] Approval date cannot be moved after an existing release date (" + minPay + ").");
                                return;
                            }
                            if (newApproved.compareTo(totalPaid) < 0) {
                                conn.rollback();
                                System.out.printf("[!] Revised ceiling (%.2f) cannot be less than total disbursed amount (%.2f).%n", newApproved, totalPaid);
                                return;
                            }
                        }
                    }
                }

                // Optimistic locking update using REVNO
                String updateSql = "UPDATE award SET studno = ?, progcode = ?, awarddt = ?, startdt = ?, enddt = ?, " +
                        "approved = ?, remarks = ?, revno = revno + 1 " +
                        "WHERE awardno = ? AND revno = ?";
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setString(1, newStudno);
                    ps.setString(2, newProgcode);
                    ps.setDate(3, Date.valueOf(newAwarddt));
                    ps.setDate(4, Date.valueOf(newStartdt));
                    ps.setDate(5, Date.valueOf(newEnddt));
                    ps.setBigDecimal(6, newApproved);
                    if (newRemarks == null) ps.setNull(7, Types.VARCHAR);
                    else ps.setString(7, newRemarks);
                    ps.setString(8, awardno);
                    ps.setInt(9, loadedRevno);

                    int updated = ps.executeUpdate();
                    if (updated == 0) {
                        conn.rollback();
                        System.out.println("[!] Stale edit rejected: another user modified this award first. Please reload and try again.");
                        return;
                    }
                }

                conn.commit();
                System.out.println("[OK] Award " + awardno + " updated successfully (New Rev: " + (loadedRevno + 1) + ").");
            } catch (SQLException ex) {
                conn.rollback();
                System.out.println("[!] Update failed: " + ex.getMessage());
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.out.println("[!] Database error: " + e.getMessage());
        }
    }

    // =========================================================================
    // 4. STATUS TRANSITION: Complete or Cancel Award
    // =========================================================================
    private static void changeAwardStatus(Scanner scanner) {
        System.out.println("\n=== COMPLETE OR CANCEL AWARD ===");
        System.out.print("Enter Award Reference (AWARDNO): ");
        String awardno = scanner.nextLine().trim();

        try (Connection conn = DatabaseConnection.getConnection()) {
            String status, remarks;
            int revno;

            try (PreparedStatement ps = conn.prepareStatement("SELECT status, remarks, revno FROM award WHERE awardno = ?")) {
                ps.setString(1, awardno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Award '" + awardno + "' not found.");
                        return;
                    }
                    status = rs.getString("status");
                    remarks = rs.getString("remarks");
                    revno = rs.getInt("revno");
                }
            }

            if (!"Active".equals(status)) {
                System.out.println("[!] Award is already '" + status + "'. Completed/Cancelled awards cannot be reopened.");
                return;
            }

            System.out.println("Select new status for " + awardno + " (Current: Active, Rev: " + revno + "):");
            System.out.println("  [1] Completed");
            System.out.println("  [2] Cancelled");
            System.out.print("Choice: ");
            String choice = scanner.nextLine().trim();

            String targetStatus;
            String updatedRemarks = remarks;

            if ("1".equals(choice)) {
                targetStatus = "Completed";
                System.out.print("Confirm marking award " + awardno + " as Completed? (yes/no): ");
                if (!"yes".equalsIgnoreCase(scanner.nextLine().trim())) {
                    System.out.println("Action cancelled.");
                    return;
                }
            } else if ("2".equals(choice)) {
                targetStatus = "Cancelled";
                System.out.print("Enter mandatory cancellation explanation: ");
                String reason = scanner.nextLine().trim();
                if (reason.isEmpty()) {
                    System.out.println("[!] Cancellation requires a meaningful explanation.");
                    return;
                }
                System.out.print("Confirm cancelling award " + awardno + "? Past releases remain preserved. (yes/no): ");
                if (!"yes".equalsIgnoreCase(scanner.nextLine().trim())) {
                    System.out.println("Action cancelled.");
                    return;
                }
                updatedRemarks = (remarks == null || remarks.isEmpty()) ? "Cancelled: " + reason : remarks + " | Cancelled: " + reason;
                if (updatedRemarks.length() > 255) updatedRemarks = updatedRemarks.substring(0, 255);
            } else {
                System.out.println("[!] Invalid option.");
                return;
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE award SET status = ?, remarks = ?, revno = revno + 1 WHERE awardno = ? AND status = 'Active' AND revno = ?")) {
                ps.setString(1, targetStatus);
                if (updatedRemarks == null) ps.setNull(2, Types.VARCHAR);
                else ps.setString(2, updatedRemarks);
                ps.setString(3, awardno);
                ps.setInt(4, revno);

                if (ps.executeUpdate() == 0) {
                    System.out.println("[!] Status change rejected due to concurrent edit. Please reload.");
                } else {
                    System.out.println("[OK] Award " + awardno + " is now " + targetStatus + ".");
                }
            }
        } catch (SQLException e) {
            System.out.println("[!] Database error: " + e.getMessage());
        }
    }

    // =========================================================================
    // 5. DELETE: Remove Erroneous Award (Only When Zero Expenses & Zero Releases)
    // =========================================================================
    private static void deleteAward(Scanner scanner) {
        System.out.println("\n=== DELETE ERRONEOUS AWARD ===");
        System.out.print("Enter Award Reference (AWARDNO) to delete: ");
        String awardno = scanner.nextLine().trim();

        try (Connection conn = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT status FROM award WHERE awardno = ?")) {
                ps.setString(1, awardno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Award '" + awardno + "' not found.");
                        return;
                    }
                }
            }

            if (hasDependentActivity(conn, awardno)) {
                System.out.println("[!] Deletion blocked: this award has recorded expenses or releases. Use 'Cancel Award' instead.");
                return;
            }

            System.out.print("Are you sure you want to permanently delete erroneous award " + awardno + "? (yes/no): ");
            if (!"yes".equalsIgnoreCase(scanner.nextLine().trim())) {
                System.out.println("Deletion aborted.");
                return;
            }

            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM award WHERE awardno = ?")) {
                ps.setString(1, awardno);
                ps.executeUpdate();
                System.out.println("[OK] Award " + awardno + " deleted.");
            }
        } catch (SQLException e) {
            System.out.println("[!] Delete failed: " + e.getMessage());
        }
    }

    // =========================================================================
    // 6. REPORT 3: Approved Awards by Program and Status
    // =========================================================================
    private static void generateReport3(Scanner scanner) {
        System.out.println("\n=== REPORT 3: APPROVED AWARDS BY PROGRAM AND STATUS ===");

        LocalDate startDate = promptDate(scanner, "Enter Inclusive Start Date (YYYY-MM-DD): ");
        LocalDate endDate = promptDate(scanner, "Enter Inclusive End Date   (YYYY-MM-DD): ");
        if (startDate.isAfter(endDate)) {
            System.out.println("[!] Start date cannot follow end date.");
            return;
        }

        System.out.print("Optional Program Code filter (leave blank for all): ");
        String progcodeFilter = scanner.nextLine().trim();

        System.out.println("Support Model filter: [1] FixedAllowance  [2] ExpenseSupport  [Enter] All");
        System.out.print("Choose model: ");
        String progtypeFilter = switch (scanner.nextLine().trim()) {
            case "1" -> "FixedAllowance";
            case "2" -> "ExpenseSupport";
            default -> "";
        };

        System.out.println("Current Award State filter: [1] Active  [2] Completed  [3] Cancelled  [Enter] All");
        System.out.print("Choose state: ");
        String statusFilter = switch (scanner.nextLine().trim()) {
            case "1" -> "Active";
            case "2" -> "Completed";
            case "3" -> "Cancelled";
            default -> "";
        };

        BigDecimal minTotal = promptNonNegativeAmount(scanner, "Minimum Total Approved Pesos (leave blank for 0.00): ");

        StringBuilder sql = new StringBuilder(
                "SELECT p.progcode, p.progname, a.status, " +
                        "COUNT(a.awardno) AS award_count, " +
                        "COUNT(DISTINCT a.studno) AS distinct_scholars, " +
                        "SUM(a.approved) AS total_approved, " +
                        "AVG(a.approved) AS avg_approved " +
                        "FROM award a " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "WHERE a.awarddt BETWEEN ? AND ? "
        );
        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(startDate));
        params.add(Date.valueOf(endDate));

        if (!progcodeFilter.isEmpty()) {
            sql.append("AND p.progcode = ? ");
            params.add(progcodeFilter);
        }
        if (!progtypeFilter.isEmpty()) {
            sql.append("AND p.progtype = ? ");
            params.add(progtypeFilter);
        }
        if (!statusFilter.isEmpty()) {
            sql.append("AND a.status = ? ");
            params.add(statusFilter);
        }

        sql.append("GROUP BY p.progcode, p.progname, a.status ")
                .append("HAVING SUM(a.approved) >= ? ")
                .append("ORDER BY total_approved DESC, p.progcode ASC, a.status ASC");
        params.add(minTotal);

        // Print Required Report Header
        System.out.println("\n==========================================================================================================");
        System.out.println("REPORT 3: APPROVED AWARDS BY PROGRAM AND STATUS");
        System.out.println("Responsible Member : Hans Martin Y. Pangan (Award Management)");
        System.out.println("Reporting Period   : " + startDate + " to " + endDate + " (Inclusive | Date Basis: Award Approval Date)");
        System.out.printf ("Filters            : Program=%s | Model=%s | State=%s | Min Total=PHP %,.2f%n",
                progcodeFilter.isEmpty() ? "ALL" : progcodeFilter,
                progtypeFilter.isEmpty() ? "ALL" : progtypeFilter,
                statusFilter.isEmpty() ? "ALL" : statusFilter,
                minTotal);
        System.out.println("==========================================================================================================");

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                System.out.printf("%-12s | %-30s | %-10s | %8s | %8s | %15s | %15s%n",
                        "PROGCODE", "PROGRAM NAME", "STATE", "AWARDS", "SCHOLARS", "TOTAL APPROVED", "AVG / AWARD");
                System.out.println("----------------------------------------------------------------------------------------------------------");

                boolean hasRows = false;
                while (rs.next()) {
                    hasRows = true;
                    System.out.printf("%-12s | %-30s | %-10s | %8d | %8d | %15.2f | %15.2f%n",
                            rs.getString("progcode"),
                            truncate(rs.getString("progname"), 30),
                            rs.getString("status"),
                            rs.getInt("award_count"),
                            rs.getInt("distinct_scholars"),
                            rs.getBigDecimal("total_approved"),
                            rs.getBigDecimal("avg_approved"));
                }

                if (!hasRows) {
                    System.out.println("No qualifying award groups found for the selected period and filters.");
                }
            }
        } catch (SQLException e) {
            System.out.println("[!] Report generation failed: " + e.getMessage());
        }
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================
    private static boolean hasDependentActivity(Connection conn, String awardno) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT (SELECT COUNT(*) FROM studycost WHERE awardno = ?) + (SELECT COUNT(*) FROM disburse WHERE awardno = ?) AS cnt")) {
            ps.setString(1, awardno);
            ps.setString(2, awardno);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt("cnt") > 0;
            }
        }
    }

    private static String promptRequiredText(Scanner scanner, String label, int maxLen) {
        while (true) {
            System.out.print(label);
            String val = scanner.nextLine().trim();
            if (!val.isEmpty() && val.length() <= maxLen) return val;
            System.out.println("[!] Required text (1 to " + maxLen + " characters). Please re-enter.");
        }
    }

    private static LocalDate promptDate(Scanner scanner, String label) {
        while (true) {
            System.out.print(label);
            try {
                return LocalDate.parse(scanner.nextLine().trim());
            } catch (DateTimeParseException e) {
                System.out.println("[!] Invalid date format. Use YYYY-MM-DD.");
            }
        }
    }

    private static LocalDate promptOptionalDate(Scanner scanner, String label) {
        while (true) {
            System.out.print(label);
            String raw = scanner.nextLine().trim();
            if (raw.isEmpty()) return null;
            try {
                return LocalDate.parse(raw);
            } catch (DateTimeParseException e) {
                System.out.println("[!] Invalid date format. Use YYYY-MM-DD or leave blank.");
            }
        }
    }

    private static LocalDate promptDateWithDefault(Scanner scanner, String label, LocalDate defaultVal) {
        while (true) {
            System.out.print(label);
            String raw = scanner.nextLine().trim();
            if (raw.isEmpty()) return defaultVal;
            try {
                return LocalDate.parse(raw);
            } catch (DateTimeParseException e) {
                System.out.println("[!] Invalid date format. Use YYYY-MM-DD.");
            }
        }
    }

    private static BigDecimal promptPositiveAmount(Scanner scanner, String label) {
        while (true) {
            System.out.print(label);
            try {
                BigDecimal val = new BigDecimal(scanner.nextLine().trim()).setScale(2, RoundingMode.HALF_UP);
                if (val.compareTo(BigDecimal.ZERO) > 0) return val;
            } catch (NumberFormatException ignored) {}
            System.out.println("[!] Enter a positive peso amount (e.g., 25000.00).");
        }
    }

    private static BigDecimal promptAmountWithDefault(Scanner scanner, String label, BigDecimal defaultVal) {
        while (true) {
            System.out.print(label);
            String raw = scanner.nextLine().trim();
            if (raw.isEmpty()) return defaultVal;
            try {
                BigDecimal val = new BigDecimal(raw).setScale(2, RoundingMode.HALF_UP);
                if (val.compareTo(BigDecimal.ZERO) > 0) return val;
            } catch (NumberFormatException ignored) {}
            System.out.println("[!] Enter a positive peso amount.");
        }
    }

    private static BigDecimal promptNonNegativeAmount(Scanner scanner, String label) {
        while (true) {
            System.out.print(label);
            String raw = scanner.nextLine().trim();
            if (raw.isEmpty()) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            try {
                BigDecimal val = new BigDecimal(raw);
                if (val.scale() <= 2 && val.compareTo(BigDecimal.ZERO) >= 0) {
                    return val.setScale(2, RoundingMode.HALF_UP);
                }
            } catch (NumberFormatException ignored) {}
            System.out.println("[!] Enter a nonnegative peso amount with at most 2 decimal places.");
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}