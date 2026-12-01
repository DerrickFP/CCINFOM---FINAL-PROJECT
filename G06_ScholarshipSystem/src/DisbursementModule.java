import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class DisbursementModule {

    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 4: DISBURSEMENT MANAGEMENT ---");
            System.out.println("  [1] Record New Disbursement Release (Create)");
            System.out.println("  [2] Search / View Disbursement Releases (Read)");
            System.out.println("  [3] Update Disbursement Release (Update)");
            System.out.println("  [4] Delete Erroneous Disbursement Release (Delete)");
            System.out.println("  [5] Report 4: Disbursement Releases by Program");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-5): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1" -> createDisbursement(scanner);
                case "2" -> searchAndViewDisbursements(scanner);
                case "3" -> updateDisbursement(scanner);
                case "4" -> deleteDisbursement(scanner);
                case "5" -> generateReport4(scanner);
                case "0" -> inModule = false;
                default -> System.out.println("[!] Invalid choice. Please enter a number from 0 to 5.");
            }
        }
    }

    // =========================================================================
    // 1. CREATE: Record Actual Monetary Release (with Award Lock & Sequence Allocation)
    // =========================================================================
    private static void createDisbursement(Scanner scanner) {
        System.out.println("\n=== RECORD NEW DISBURSEMENT RELEASE ===");

        try (Connection conn = DatabaseConnection.getConnection()) {
            // Load only Active awards with scholar, program model, released total, and approved expense total
            String listSql =
                    "SELECT a.awardno, a.studno, s.fullname, a.progcode, p.progname, p.progtype, " +
                            "a.awarddt, a.startdt, a.enddt, a.approved, " +
                            "(SELECT COALESCE(SUM(d.amount), 0) FROM disburse d WHERE d.awardno = a.awardno) AS total_released, " +
                            "(SELECT COALESCE(SUM(c.amount), 0) FROM studycost c WHERE c.awardno = a.awardno) AS total_costs " +
                            "FROM award a " +
                            "JOIN scholar s ON a.studno = s.studno " +
                            "JOIN program p ON a.progcode = p.progcode " +
                            "WHERE a.status = 'Active' " +
                            "ORDER BY a.awarddt DESC, a.awardno ASC";

            List<String> activeAwardnos = new ArrayList<>();
            System.out.println("\nEligible Active Awards:");
            System.out.println("-----------------------------------------------------------------------------------------------------------------------");
            System.out.printf("%-14s | %-12s %-20s | %-10s %-14s | %12s | %12s | %12s%n",
                    "AWARDNO", "STUDNO", "SCHOLAR", "PROGCODE", "MODEL", "APPROVED", "RELEASED", "EXP_SUPPORT");
            System.out.println("-----------------------------------------------------------------------------------------------------------------------");

            try (PreparedStatement ps = conn.prepareStatement(listSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String awardno = rs.getString("awardno");
                    activeAwardnos.add(awardno);
                    String model = rs.getString("progtype");
                    String expCol = "ExpenseSupport".equals(model)
                            ? String.format("%,12.2f", rs.getBigDecimal("total_costs"))
                            : "         N/A";

                    System.out.printf("%-14s | %-12s %-20s | %-10s %-14s | %,12.2f | %,12.2f | %s%n",
                            awardno,
                            rs.getString("studno"),
                            truncate(rs.getString("fullname"), 20),
                            rs.getString("progcode"),
                            model,
                            rs.getBigDecimal("approved"),
                            rs.getBigDecimal("total_released"),
                            expCol);
                }
            }

            if (activeAwardnos.isEmpty()) {
                System.out.println("[!] No Active awards are available. Releases can only be recorded under an Active award.");
                return;
            }

            String awardno = promptRequiredText(scanner, "\nEnter Active Award Reference (AWARDNO): ", 16);
            if (!activeAwardnos.contains(awardno)) {
                System.out.println("[!] Award reference either does not exist or is not currently 'Active'.");
                return;
            }

            // Inspect selected award context before prompting release details
            String scholarName, progcode, progname, progtype;
            LocalDate awarddt, startdt, enddt;
            BigDecimal approved, totalReleased, totalCosts;
            int proposedSeq;

            String ctxSql =
                    "SELECT a.awardno, a.studno, s.fullname, a.progcode, p.progname, p.progtype, " +
                            "a.awarddt, a.startdt, a.enddt, a.approved, " +
                            "(SELECT COALESCE(SUM(d.amount), 0) FROM disburse d WHERE d.awardno = a.awardno) AS total_released, " +
                            "(SELECT COALESCE(SUM(c.amount), 0) FROM studycost c WHERE c.awardno = a.awardno) AS total_costs, " +
                            "(SELECT COALESCE(MAX(d.payseq), 0) + 1 FROM disburse d WHERE d.awardno = a.awardno) AS next_seq " +
                            "FROM award a " +
                            "JOIN scholar s ON a.studno = s.studno " +
                            "JOIN program p ON a.progcode = p.progcode " +
                            "WHERE a.awardno = ? AND a.status = 'Active'";

            try (PreparedStatement ps = conn.prepareStatement(ctxSql)) {
                ps.setString(1, awardno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Award is no longer Active.");
                        return;
                    }
                    scholarName = rs.getString("fullname");
                    progcode = rs.getString("progcode");
                    progname = rs.getString("progname");
                    progtype = rs.getString("progtype");
                    awarddt = rs.getDate("awarddt").toLocalDate();
                    startdt = rs.getDate("startdt").toLocalDate();
                    enddt = rs.getDate("enddt").toLocalDate();
                    approved = rs.getBigDecimal("approved");
                    totalReleased = rs.getBigDecimal("total_released");
                    totalCosts = rs.getBigDecimal("total_costs");
                    proposedSeq = rs.getInt("next_seq");

                    BigDecimal remainingCeiling = approved.subtract(totalReleased);
                    System.out.println("\n--- Selected Award Context ---");
                    System.out.println("  Award Ref          : " + awardno + " (Proposed Next Sequence: #" + proposedSeq + ")");
                    System.out.println("  Scholar            : " + rs.getString("studno") + " - " + scholarName);
                    System.out.println("  Program & Model    : " + progcode + " - " + progname + " [" + progtype + "]");
                    System.out.println("  Approval / Coverage: Approved " + awarddt + " | Coverage " + startdt + " to " + enddt);
                    System.out.printf ("  Approved Ceiling   : PHP %,.2f%n", approved);
                    System.out.printf ("  Cumulative Released: PHP %,.2f (Remaining Ceiling: PHP %,.2f)%n",
                            totalReleased, remainingCeiling);

                    if ("ExpenseSupport".equals(progtype)) {
                        BigDecimal availableSupport = totalCosts.subtract(totalReleased);
                        System.out.printf("  Approved Expenses  : PHP %,.2f (Available Expense Support: PHP %,.2f)%n",
                                totalCosts, availableSupport);
                        if (availableSupport.compareTo(BigDecimal.ZERO) <= 0) {
                            System.out.println("[!] No available approved expense support remaining to disburse under this award.");
                            return;
                        }
                    } else if (remainingCeiling.compareTo(BigDecimal.ZERO) <= 0) {
                        System.out.println("[!] Approved award ceiling has already been fully disbursed.");
                        return;
                    }
                }
            }

            // Collect release inputs
            LocalDate paydate = promptDate(scanner, "\nEnter Actual Release Date (YYYY-MM-DD): ");
            if (paydate.isBefore(awarddt)) {
                System.out.println("[!] Release date (" + paydate + ") cannot be earlier than award approval date (" + awarddt + ").");
                return;
            }
            if (paydate.isAfter(LocalDate.now())) {
                System.out.println("[!] Release date cannot be in the future.");
                return;
            }

            String payref = promptRequiredText(scanner, "Enter Supporting Voucher / Remittance Reference (PAYREF, max 40 chars): ", 40);
            BigDecimal amount = promptPositiveAmount(scanner, "Enter Actual Release Amount in Pesos: ");
            String paymode = promptPayMode(scanner);

            System.out.print("Enter Transaction Payee [Press Enter for '" + scholarName + "']: ");
            String payeeInput = scanner.nextLine().trim();
            String payee = payeeInput.isEmpty() ? scholarName : payeeInput;
            if (payee.isEmpty() || payee.length() > 120) {
                System.out.println("[!] Payee must be between 1 and 120 characters.");
                return;
            }

            System.out.print("Enter Optional Remarks (leave blank for none): ");
            String remarks = scanner.nextLine().trim();
            if (remarks.length() > 255) {
                System.out.println("[!] Remarks cannot exceed 255 characters.");
                return;
            }

            // Coordinated transaction: lock parent award, re-verify limits, allocate next PAYSEQ, insert
            conn.setAutoCommit(false);
            try {
                BigDecimal lockedApproved;
                LocalDate lockedAwarddt;
                String lockedStatus;
                String lockedProgtype;

                String lockSql =
                        "SELECT a.approved, a.awarddt, a.status, p.progtype " +
                                "FROM award a JOIN program p ON a.progcode = p.progcode " +
                                "WHERE a.awardno = ? FOR UPDATE";
                try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            System.out.println("[!] Award no longer exists.");
                            return;
                        }
                        lockedApproved = rs.getBigDecimal("approved");
                        lockedAwarddt = rs.getDate("awarddt").toLocalDate();
                        lockedStatus = rs.getString("status");
                        lockedProgtype = rs.getString("progtype");
                    }
                }

                if (!"Active".equals(lockedStatus)) {
                    conn.rollback();
                    System.out.println("[!] Save rejected: award status changed to '" + lockedStatus + "'.");
                    return;
                }
                if (paydate.isBefore(lockedAwarddt) || paydate.isAfter(LocalDate.now())) {
                    conn.rollback();
                    System.out.println("[!] Save rejected: release date violates award approval chronology.");
                    return;
                }

                BigDecimal currentReleased = BigDecimal.ZERO;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(SUM(amount), 0) AS total FROM disburse WHERE awardno = ?")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) currentReleased = rs.getBigDecimal("total");
                    }
                }

                BigDecimal newCumulative = currentReleased.add(amount);
                if (newCumulative.compareTo(lockedApproved) > 0) {
                    conn.rollback();
                    System.out.printf("[!] Save rejected: cumulative releases (PHP %,.2f) would exceed approved ceiling (PHP %,.2f).%n",
                            newCumulative, lockedApproved);
                    return;
                }

                if ("ExpenseSupport".equals(lockedProgtype)) {
                    BigDecimal currentCosts = BigDecimal.ZERO;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT COALESCE(SUM(amount), 0) AS total FROM studycost WHERE awardno = ?")) {
                        ps.setString(1, awardno);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) currentCosts = rs.getBigDecimal("total");
                        }
                    }
                    if (newCumulative.compareTo(currentCosts) > 0) {
                        conn.rollback();
                        System.out.printf("[!] Save rejected: cumulative releases (PHP %,.2f) cannot exceed cumulative approved expenses (PHP %,.2f).%n",
                                newCumulative, currentCosts);
                        return;
                    }
                }

                int allocatedSeq = 1;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(payseq), 0) + 1 AS next_seq FROM disburse WHERE awardno = ?")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) allocatedSeq = rs.getInt("next_seq");
                    }
                }

                if (allocatedSeq > 65535) {
                    conn.rollback();
                    System.out.println("[!] Maximum release sequence limit reached for this award.");
                    return;
                }

                String insertSql =
                        "INSERT INTO disburse (awardno, payseq, paydate, payref, amount, paymode, payee, remarks, revno) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)";
                try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                    ps.setString(1, awardno);
                    ps.setInt(2, allocatedSeq);
                    ps.setDate(3, Date.valueOf(paydate));
                    ps.setString(4, payref);
                    ps.setBigDecimal(5, amount);
                    ps.setString(6, paymode);
                    ps.setString(7, payee);
                    if (remarks.isEmpty()) ps.setNull(8, Types.VARCHAR);
                    else ps.setString(8, remarks);
                    ps.executeUpdate();
                }

                conn.commit();
                System.out.printf("[OK] Release recorded: Award %s | Seq #%d | PHP %,.2f | Ref: %s (Rev: 1).%n",
                        awardno, allocatedSeq, amount, payref);
            } catch (SQLException ex) {
                conn.rollback();
                System.out.println("[!] Failed to record disbursement: " + ex.getMessage());
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            System.out.println("[!] Database error: " + e.getMessage());
        }
    }

    // =========================================================================
    // 2. READ: Search & View Disbursement Releases + Award Context
    // =========================================================================
    private static void searchAndViewDisbursements(Scanner scanner) {
        System.out.println("\n=== SEARCH / VIEW DISBURSEMENT RELEASES ===");
        System.out.println("Leave any filter blank to skip that restriction.");

        System.out.print("Award Reference (AWARDNO, or leave blank to search by other filters): ");
        String awardnoFilter = scanner.nextLine().trim();

        if (!awardnoFilter.isEmpty()) {
            try (Connection conn = DatabaseConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM award WHERE awardno = ?")) {
                ps.setString(1, awardnoFilter);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Integer quickSeq = promptOptionalPositiveInt(
                                scanner, "Within-Award Sequence # (PAYSEQ, or press Enter to list all releases for " + awardnoFilter + "): ");
                        if (quickSeq != null) {
                            viewDisbursementDetails(conn, awardnoFilter, quickSeq);
                            return;
                        }
                        listAndInspectReleases(conn, scanner,
                                "SELECT d.awardno, d.payseq, d.paydate, d.payref, d.amount, d.paymode, d.payee, d.revno, " +
                                        "a.studno, s.fullname, a.progcode, p.progname, a.status " +
                                        "FROM disburse d " +
                                        "JOIN award a ON d.awardno = a.awardno " +
                                        "JOIN scholar s ON a.studno = s.studno " +
                                        "JOIN program p ON a.progcode = p.progcode " +
                                        "WHERE d.awardno = ? " +
                                        "ORDER BY d.paydate DESC, d.awardno ASC, d.payseq ASC",
                                List.of(awardnoFilter));
                        return;
                    }
                }
            } catch (SQLException e) {
                System.out.println("[!] Lookup failed: " + e.getMessage());
                return;
            }
            System.out.println("No exact match for '" + awardnoFilter + "'. Continuing with partial/filtered search...");
        }

        Integer payseqFilter = promptOptionalPositiveInt(scanner, "Within-Award Sequence # (PAYSEQ, or blank): ");

        System.out.print("Scholar Student Number or Name: ");
        String studentFilter = scanner.nextLine().trim();

        System.out.print("Program Code or Name: ");
        String programFilter = scanner.nextLine().trim();

        System.out.print("Supporting Voucher / Release Reference (PAYREF): ");
        String payrefFilter = scanner.nextLine().trim();

        String paymodeFilter;
        while (true) {
            System.out.println("Payment Method: [1] Bank  [2] Check  [3] Cash  [Enter] All");
            System.out.print("Choose method: ");
            String modeRaw = scanner.nextLine().trim();
            if (modeRaw.isEmpty()) {
                paymodeFilter = "";
                break;
            } else if ("1".equals(modeRaw)) {
                paymodeFilter = "Bank";
                break;
            } else if ("2".equals(modeRaw)) {
                paymodeFilter = "Check";
                break;
            } else if ("3".equals(modeRaw)) {
                paymodeFilter = "Cash";
                break;
            } else {
                System.out.println("[!] Invalid choice. Enter 1, 2, 3, or press Enter for All.");
            }
        }

        LocalDate payFrom, payTo;
        while (true) {
            payFrom = promptOptionalDate(scanner, "Release Date From (YYYY-MM-DD, or blank): ");
            payTo = promptOptionalDate(scanner, "Release Date To   (YYYY-MM-DD, or blank): ");
            if (payFrom != null && payTo != null && payFrom.isAfter(payTo)) {
                System.out.println("[!] Release start date cannot follow end date. Please re-enter.");
            } else {
                break;
            }
        }

        StringBuilder sql = new StringBuilder(
                "SELECT d.awardno, d.payseq, d.paydate, d.payref, d.amount, d.paymode, d.payee, d.revno, " +
                        "a.studno, s.fullname, a.progcode, p.progname, a.status " +
                        "FROM disburse d " +
                        "JOIN award a ON d.awardno = a.awardno " +
                        "JOIN scholar s ON a.studno = s.studno " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "WHERE 1=1 "
        );
        List<Object> params = new ArrayList<>();

        if (!awardnoFilter.isEmpty()) {
            sql.append("AND d.awardno LIKE ? ");
            params.add("%" + awardnoFilter + "%");
        }
        if (payseqFilter != null) {
            sql.append("AND d.payseq = ? ");
            params.add(payseqFilter);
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
        if (!payrefFilter.isEmpty()) {
            sql.append("AND d.payref LIKE ? ");
            params.add("%" + payrefFilter + "%");
        }
        if (!paymodeFilter.isEmpty()) {
            sql.append("AND d.paymode = ? ");
            params.add(paymodeFilter);
        }
        if (payFrom != null) {
            sql.append("AND d.paydate >= ? ");
            params.add(Date.valueOf(payFrom));
        }
        if (payTo != null) {
            sql.append("AND d.paydate <= ? ");
            params.add(Date.valueOf(payTo));
        }

        // Ordered by newest release date, then award reference and sequence; shared vouchers remain distinct rows
        sql.append("ORDER BY d.paydate DESC, d.awardno ASC, d.payseq ASC");

        try (Connection conn = DatabaseConnection.getConnection()) {
            listAndInspectReleases(conn, scanner, sql.toString(), params);
        } catch (SQLException e) {
            System.out.println("[!] Search failed: " + e.getMessage());
        }
    }

    private static void listAndInspectReleases(Connection conn, Scanner scanner, String sql, List<Object> params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }

            boolean anyRows = false;
            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("\n----------------------------------------------------------------------------------------------------------------------------------");
                System.out.printf("%-14s | %-4s | %-10s | %-16s | %12s | %-5s | %-20s | %-12s %-18s | %-10s%n",
                        "AWARDNO", "SEQ", "PAYDATE", "PAYREF", "AMOUNT", "MODE", "PAYEE", "STUDNO", "SCHOLAR", "PROGCODE");
                System.out.println("----------------------------------------------------------------------------------------------------------------------------------");

                while (rs.next()) {
                    anyRows = true;
                    System.out.printf("%-14s | #%-3d | %-10s | %-16s | %,12.2f | %-5s | %-20s | %-12s %-18s | %-10s%n",
                            rs.getString("awardno"),
                            rs.getInt("payseq"),
                            rs.getDate("paydate"),
                            truncate(rs.getString("payref"), 16),
                            rs.getBigDecimal("amount"),
                            rs.getString("paymode"),
                            truncate(rs.getString("payee"), 20),
                            rs.getString("studno"),
                            truncate(rs.getString("fullname"), 18),
                            rs.getString("progcode"));
                }
            }

            if (!anyRows) {
                System.out.println("No disbursement releases matched your search criteria (this does not imply that no awards or approved expenses exist).");
                return;
            }

            System.out.print("\nInspect a specific release? Enter AWARDNO (or press Enter to return): ");
            String selAwardno = scanner.nextLine().trim();
            if (!selAwardno.isEmpty()) {
                Integer selPayseq = promptOptionalPositiveInt(scanner, "Enter Sequence # (PAYSEQ): ");
                if (selPayseq != null) {
                    viewDisbursementDetails(conn, selAwardno, selPayseq);
                } else {
                    System.out.println("[!] Valid sequence number required.");
                }
            }
        }
    }

    private static void viewDisbursementDetails(Connection conn, String awardno, int payseq) throws SQLException {
        String sql =
                "SELECT d.*, a.studno, s.fullname, a.progcode, p.progname, p.progtype, ag.agenname, " +
                        "a.awarddt, a.startdt, a.enddt, a.approved, a.status, " +
                        "(SELECT COALESCE(SUM(d2.amount), 0) FROM disburse d2 WHERE d2.awardno = a.awardno) AS total_released, " +
                        "(SELECT COALESCE(SUM(c.amount), 0) FROM studycost c WHERE c.awardno = a.awardno) AS total_costs " +
                        "FROM disburse d " +
                        "JOIN award a ON d.awardno = a.awardno " +
                        "JOIN scholar s ON a.studno = s.studno " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "JOIN agency ag ON p.agencode = ag.agencode " +
                        "WHERE d.awardno = ? AND d.payseq = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, awardno);
            ps.setInt(2, payseq);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("[!] Release " + awardno + " Seq #" + payseq + " not found.");
                    return;
                }
                String progtype = rs.getString("progtype");
                BigDecimal approved = rs.getBigDecimal("approved");
                BigDecimal totalReleased = rs.getBigDecimal("total_released");

                System.out.println("\n==================== DISBURSEMENT RELEASE DETAILS ====================");
                System.out.println("Release ID     : " + rs.getString("awardno") + " | Sequence #" + rs.getInt("payseq")
                        + " (Rev " + rs.getInt("revno") + ")");
                System.out.println("Release Date   : " + rs.getDate("paydate"));
                System.out.println("Supporting Ref : " + rs.getString("payref"));
                System.out.printf ("Amount Paid    : PHP %,.2f (%s)%n", rs.getBigDecimal("amount"), rs.getString("paymode"));
                System.out.println("Payee (Record) : " + rs.getString("payee"));
                System.out.println("Remarks        : " + (rs.getString("remarks") == null ? "(none)" : rs.getString("remarks")));
                System.out.println("--- Parent Award Context ---");
                System.out.println("Scholar        : " + rs.getString("studno") + " - " + rs.getString("fullname"));
                System.out.println("Program        : " + rs.getString("progcode") + " - " + rs.getString("progname")
                        + " [" + progtype + "] (" + rs.getString("agenname") + ")");
                System.out.println("Award Status   : " + rs.getString("status") + " | Approved: " + rs.getDate("awarddt")
                        + " | Coverage: " + rs.getDate("startdt") + " to " + rs.getDate("enddt"));
                System.out.printf ("Award Ceiling  : PHP %,.2f | Cumulative Released: PHP %,.2f%n", approved, totalReleased);
                if ("ExpenseSupport".equals(progtype)) {
                    System.out.printf("Approved Costs : PHP %,.2f%n", rs.getBigDecimal("total_costs"));
                }
            }
        }
    }

    // =========================================================================
    // 3. UPDATE: Edit Disbursement Release (Protects Key, Checks Limits & REVNO)
    // =========================================================================
    private static void updateDisbursement(Scanner scanner) {
        System.out.println("\n=== UPDATE DISBURSEMENT RELEASE ===");
        String awardno = promptRequiredText(scanner, "Enter Award Reference (AWARDNO): ", 16);
        Integer payseq = promptOptionalPositiveInt(scanner, "Enter Within-Award Sequence # (PAYSEQ): ");
        if (payseq == null) {
            System.out.println("[!] Valid positive sequence number required.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            LocalDate currentPaydate, awarddt;
            String currentPayref, currentPaymode, currentPayee, currentRemarks, awardStatus, progtype;
            BigDecimal currentAmount, approved;
            int loadedRevno;

            String loadSql =
                    "SELECT d.*, a.awarddt, a.approved, a.status, p.progtype " +
                            "FROM disburse d " +
                            "JOIN award a ON d.awardno = a.awardno " +
                            "JOIN program p ON a.progcode = p.progcode " +
                            "WHERE d.awardno = ? AND d.payseq = ?";

            try (PreparedStatement ps = conn.prepareStatement(loadSql)) {
                ps.setString(1, awardno);
                ps.setInt(2, payseq);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Release " + awardno + " Seq #" + payseq + " not found.");
                        return;
                    }
                    currentPaydate = rs.getDate("paydate").toLocalDate();
                    currentPayref = rs.getString("payref");
                    currentAmount = rs.getBigDecimal("amount");
                    currentPaymode = rs.getString("paymode");
                    currentPayee = rs.getString("payee");
                    currentRemarks = rs.getString("remarks");
                    loadedRevno = rs.getInt("revno");
                    awarddt = rs.getDate("awarddt").toLocalDate();
                    approved = rs.getBigDecimal("approved");
                    awardStatus = rs.getString("status");
                    progtype = rs.getString("progtype");
                }
            }

            if (!"Active".equals(awardStatus)) {
                System.out.println("[!] Parent award is '" + awardStatus + "'. Ordinary release edits are restricted to Active awards.");
                return;
            }

            System.out.println("\nLoaded Release " + awardno + " Seq #" + payseq + " (Rev " + loadedRevno + ") — press Enter to keep current value:");
            System.out.println("  Award Ref & Seq (locked): " + awardno + " / #" + payseq);

            LocalDate newPaydate = promptDateWithDefault(scanner, "  Release Date [" + currentPaydate + "]: ", currentPaydate);
            if (newPaydate.isBefore(awarddt) || newPaydate.isAfter(LocalDate.now())) {
                System.out.println("[!] Release date must be on or after award approval (" + awarddt + ") and not in the future.");
                return;
            }

            System.out.print("  Supporting Ref [" + currentPayref + "]: ");
            String inPayref = scanner.nextLine().trim();
            String newPayref = inPayref.isEmpty() ? currentPayref : inPayref;
            if (newPayref.length() > 40) {
                System.out.println("[!] Supporting reference cannot exceed 40 characters.");
                return;
            }

            BigDecimal newAmount = promptAmountWithDefault(scanner, "  Amount [" + currentAmount + "]: ", currentAmount);

            System.out.println("  Payment Method [" + currentPaymode + "]: [1] Bank  [2] Check  [3] Cash  [Enter] Keep current");
            System.out.print("  Choose method: ");
            String modeChoice = scanner.nextLine().trim();
            String newPaymode;
            if (modeChoice.isEmpty()) {
                newPaymode = currentPaymode;
            } else {
                newPaymode = switch (modeChoice) {
                    case "1" -> "Bank";
                    case "2" -> "Check";
                    case "3" -> "Cash";
                    default -> null;
                };
                if (newPaymode == null) {
                    System.out.println("[!] Invalid payment method choice.");
                    return;
                }
            }

            System.out.print("  Payee [" + currentPayee + "]: ");
            String inPayee = scanner.nextLine().trim();
            String newPayee = inPayee.isEmpty() ? currentPayee : inPayee;
            if (newPayee.length() > 120) {
                System.out.println("[!] Payee cannot exceed 120 characters.");
                return;
            }

            System.out.print("  Remarks [" + (currentRemarks == null ? "" : currentRemarks) + "] (type '-' to clear): ");
            String inRemarks = scanner.nextLine().trim();
            String newRemarks = inRemarks.isEmpty() ? currentRemarks : ("-".equals(inRemarks) ? null : inRemarks);
            if (newRemarks != null && newRemarks.length() > 255) {
                System.out.println("[!] Remarks cannot exceed 255 characters.");
                return;
            }

            // Coordinated update with award lock and optimistic REVNO lock
            conn.setAutoCommit(false);
            try {
                BigDecimal lockedApproved;
                LocalDate lockedAwarddt;
                String lockedStatus, lockedProgtype;

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT a.approved, a.awarddt, a.status, p.progtype FROM award a JOIN program p ON a.progcode = p.progcode WHERE a.awardno = ? FOR UPDATE")) {
                    ps.setString(1, awardno);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            System.out.println("[!] Parent award not found.");
                            return;
                        }
                        lockedApproved = rs.getBigDecimal("approved");
                        lockedAwarddt = rs.getDate("awarddt").toLocalDate();
                        lockedStatus = rs.getString("status");
                        lockedProgtype = rs.getString("progtype");
                    }
                }

                if (!"Active".equals(lockedStatus) || newPaydate.isBefore(lockedAwarddt) || newPaydate.isAfter(LocalDate.now())) {
                    conn.rollback();
                    System.out.println("[!] Edit rejected: award state or approval chronology constraint violated.");
                    return;
                }

                BigDecimal otherReleased = BigDecimal.ZERO;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(SUM(amount), 0) AS total FROM disburse WHERE awardno = ? AND payseq <> ?")) {
                    ps.setString(1, awardno);
                    ps.setInt(2, payseq);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) otherReleased = rs.getBigDecimal("total");
                    }
                }

                BigDecimal revisedTotal = otherReleased.add(newAmount);
                if (revisedTotal.compareTo(lockedApproved) > 0) {
                    conn.rollback();
                    System.out.printf("[!] Edit rejected: revised total releases (PHP %,.2f) would exceed approved ceiling (PHP %,.2f).%n",
                            revisedTotal, lockedApproved);
                    return;
                }

                if ("ExpenseSupport".equals(lockedProgtype)) {
                    BigDecimal totalCosts = BigDecimal.ZERO;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT COALESCE(SUM(amount), 0) AS total FROM studycost WHERE awardno = ?")) {
                        ps.setString(1, awardno);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) totalCosts = rs.getBigDecimal("total");
                        }
                    }
                    if (revisedTotal.compareTo(totalCosts) > 0) {
                        conn.rollback();
                        System.out.printf("[!] Edit rejected: revised total releases (PHP %,.2f) cannot exceed approved expenses (PHP %,.2f).%n",
                                revisedTotal, totalCosts);
                        return;
                    }
                }

                String updateSql =
                        "UPDATE disburse SET paydate = ?, payref = ?, amount = ?, paymode = ?, payee = ?, remarks = ?, revno = revno + 1 " +
                                "WHERE awardno = ? AND payseq = ? AND revno = ?";
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setDate(1, Date.valueOf(newPaydate));
                    ps.setString(2, newPayref);
                    ps.setBigDecimal(3, newAmount);
                    ps.setString(4, newPaymode);
                    ps.setString(5, newPayee);
                    if (newRemarks == null) ps.setNull(6, Types.VARCHAR);
                    else ps.setString(6, newRemarks);
                    ps.setString(7, awardno);
                    ps.setInt(8, payseq);
                    ps.setInt(9, loadedRevno);

                    if (ps.executeUpdate() == 0) {
                        conn.rollback();
                        System.out.println("[!] Stale edit rejected: another user modified this release first. Please reload and try again.");
                        return;
                    }
                }

                conn.commit();
                System.out.println("[OK] Release " + awardno + " Seq #" + payseq + " updated successfully (New Rev: " + (loadedRevno + 1) + ").");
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
    // 4. DELETE: Controlled Deletion of Verified Erroneous Release (No Renumbering)
    // =========================================================================
    private static void deleteDisbursement(Scanner scanner) {
        System.out.println("\n=== DELETE ERRONEOUS DISBURSEMENT RELEASE ===");
        String awardno = promptRequiredText(scanner, "Enter Award Reference (AWARDNO): ", 16);
        Integer payseq = promptOptionalPositiveInt(scanner, "Enter Within-Award Sequence # (PAYSEQ): ");
        if (payseq == null) {
            System.out.println("[!] Valid positive sequence number required.");
            return;
        }

        try (Connection conn = DatabaseConnection.getConnection()) {
            int revno;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT paydate, payref, amount, paymode, payee, revno FROM disburse WHERE awardno = ? AND payseq = ?")) {
                ps.setString(1, awardno);
                ps.setInt(2, payseq);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("[!] Release " + awardno + " Seq #" + payseq + " not found.");
                        return;
                    }
                    revno = rs.getInt("revno");
                    System.out.printf("Loaded Release: %s Seq #%d | Date: %s | Ref: %s | Amount: PHP %,.2f | Mode: %s | Payee: %s (Rev %d)%n",
                            awardno, payseq, rs.getDate("paydate"), rs.getString("payref"),
                            rs.getBigDecimal("amount"), rs.getString("paymode"), rs.getString("payee"), revno);
                }
            }

            System.out.println("[!] WARNING: Real payments must never be deleted to simulate a refund or reversal.");
            System.out.print("Confirm this entry is a verified error that never occurred and delete permanently? (yes/no): ");
            if (!"yes".equalsIgnoreCase(scanner.nextLine().trim())) {
                System.out.println("Deletion aborted.");
                return;
            }

            // Delete without renumbering existing sequences
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM disburse WHERE awardno = ? AND payseq = ? AND revno = ?")) {
                ps.setString(1, awardno);
                ps.setInt(2, payseq);
                ps.setInt(3, revno);

                if (ps.executeUpdate() == 0) {
                    System.out.println("[!] Deletion rejected: record was modified or removed concurrently. Please reload.");
                } else {
                    System.out.println("[OK] Erroneous release " + awardno + " Seq #" + payseq + " deleted (existing sequence numbers preserved).");
                }
            }
        } catch (SQLException e) {
            System.out.println("[!] Delete failed: " + e.getMessage());
        }
    }

    // =========================================================================
    // 5. REPORT 4: Disbursement Releases by Program
    // =========================================================================
    private static void generateReport4(Scanner scanner) {
        System.out.println("\n=== REPORT 4: DISBURSEMENT RELEASES BY PROGRAM ===");

        LocalDate startDate = promptDate(scanner, "Enter Inclusive Start Date (YYYY-MM-DD, e.g. 2025-01-01): ");
        LocalDate endDate = promptDate(scanner, "Enter Inclusive End Date   (YYYY-MM-DD, e.g. 2025-12-31): ");
        if (startDate.isAfter(endDate)) {
            System.out.println("[!] Start date cannot follow end date.");
            return;
        }

        System.out.print("Optional Program Code filter (leave blank for all): ");
        String progcodeFilter = scanner.nextLine().trim();

        System.out.print("Optional Student Number filter (leave blank for all): ");
        String studnoFilter = scanner.nextLine().trim();

        System.out.println("Support Model filter: [1] FixedAllowance  [2] ExpenseSupport  [Enter] All");
        System.out.print("Choose model: ");
        String progtypeFilter = switch (scanner.nextLine().trim()) {
            case "1" -> "FixedAllowance";
            case "2" -> "ExpenseSupport";
            default -> "";
        };

        BigDecimal minTotalReleased = promptNonNegativeAmount(
                scanner, "Minimum Total Released Pesos (leave blank for 0.00): ");

        StringBuilder sql = new StringBuilder(
                "SELECT p.progcode, p.progname, " +
                        "COUNT(*) AS release_count, " +
                        "COUNT(DISTINCT d.awardno) AS distinct_paid_awards, " +
                        "COUNT(DISTINCT a.studno) AS distinct_scholars, " +
                        "SUM(d.amount) AS total_released " +
                        "FROM disburse d " +
                        "JOIN award a ON d.awardno = a.awardno " +
                        "JOIN program p ON a.progcode = p.progcode " +
                        "WHERE d.paydate BETWEEN ? AND ? "
        );
        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(startDate));
        params.add(Date.valueOf(endDate));

        if (!progcodeFilter.isEmpty()) {
            sql.append("AND p.progcode = ? ");
            params.add(progcodeFilter);
        }
        if (!studnoFilter.isEmpty()) {
            sql.append("AND a.studno = ? ");
            params.add(studnoFilter);
        }
        if (!progtypeFilter.isEmpty()) {
            sql.append("AND p.progtype = ? ");
            params.add(progtypeFilter);
        }

        sql.append("GROUP BY p.progcode, p.progname ")
                .append("HAVING SUM(d.amount) >= ? ")
                .append("ORDER BY total_released DESC, p.progcode ASC");
        params.add(minTotalReleased);

        // Required Report Header
        System.out.println("\n==========================================================================================================");
        System.out.println("REPORT 4: DISBURSEMENT RELEASES BY PROGRAM");
        System.out.println("Responsible Member : Hans Martin Y. Pangan (Disbursement Management)");
        System.out.println("Reporting Period   : " + startDate + " to " + endDate + " (Inclusive | Date Basis: Actual Release Date)");
        System.out.printf ("Filters            : Program=%s | Student=%s | Model=%s | Min Total Released=PHP %,.2f%n",
                progcodeFilter.isEmpty() ? "ALL" : progcodeFilter,
                studnoFilter.isEmpty() ? "ALL" : studnoFilter,
                progtypeFilter.isEmpty() ? "ALL" : progtypeFilter,
                minTotalReleased);
        System.out.println("==========================================================================================================");

        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                System.out.printf("%-12s | %-32s | %10s | %12s | %10s | %16s%n",
                        "PROGCODE", "PROGRAM NAME", "RELEASES", "PAID AWARDS", "SCHOLARS", "TOTAL RELEASED");
                System.out.println("----------------------------------------------------------------------------------------------------------");

                boolean hasRows = false;
                while (rs.next()) {
                    hasRows = true;
                    System.out.printf("%-12s | %-32s | %10d | %12d | %10d | %16.2f%n",
                            rs.getString("progcode"),
                            truncate(rs.getString("progname"), 32),
                            rs.getInt("release_count"),
                            rs.getInt("distinct_paid_awards"),
                            rs.getInt("distinct_scholars"),
                            rs.getBigDecimal("total_released"));
                }

                if (!hasRows) {
                    System.out.println("No qualifying saved disbursement releases found for the selected period and filters.");
                }
            }
        } catch (SQLException e) {
            System.out.println("[!] Report generation failed: " + e.getMessage());
        }
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================
    private static String promptPayMode(Scanner scanner) {
        while (true) {
            System.out.println("Select Release Method (PAYMODE): [1] Bank  [2] Check  [3] Cash");
            System.out.print("Choice (1-3): ");
            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1":
                    return "Bank";
                case "2":
                    return "Check";
                case "3":
                    return "Cash";
                default:
                    System.out.println("[!] Invalid option. Enter 1 for Bank, 2 for Check, or 3 for Cash.");
            }
        }
    }

    private static Integer promptOptionalPositiveInt(Scanner scanner, String label) {
        while (true) {
            System.out.print(label);
            String raw = scanner.nextLine().trim();
            if (raw.isEmpty()) return null;
            try {
                int val = Integer.parseInt(raw);
                if (val > 0) return val;
            } catch (NumberFormatException ignored) {}
            System.out.println("[!] Enter a positive whole number or leave blank.");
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
            System.out.println("[!] Enter a positive peso amount (e.g., 15000.00).");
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