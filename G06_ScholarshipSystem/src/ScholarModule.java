import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.regex.Pattern;

public class ScholarModule {

    // email pattern
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    public static void openMenu(Scanner scanner) {
        try (Connection conn = DatabaseConnection.getConnection()) {
            if (conn == null) {
                System.out.println("[DB ERROR] Failed to establish database connection.\n");
                return;
            }
            showMenu(conn, scanner);
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Database connection error: " + e.getMessage() + "\n");
        }
    }

    public static void showMenu(Connection conn, Scanner scanner) {
        while (true) {
            System.out.println("\n=======================================================");
            System.out.println("   MODULE 1: SCHOLAR REGISTRATION & AWARD REPORT");
            System.out.println("=======================================================");
            System.out.println("  [1] Add New Scholar (Create)");
            System.out.println("  [2] Search / View Scholars (Read)");
            System.out.println("  [3] Update Scholar Profile / College (Update)");
            System.out.println("  [4] Delete Erroneous Scholar (Delete)");
            System.out.println("  [5] Report 1: Scholar Award Participation");
            System.out.println("  [0] Return to Main Menu");
            System.out.println("=======================================================");
            System.out.print("Select an option (0-5): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    addNewScholar(conn, scanner);
                    break;
                case "2":
                    searchAndViewScholars(conn, scanner);
                    break;
                case "3":
                    updateScholarAndCollege(conn, scanner);
                    break;
                case "4":
                    deleteScholar(conn, scanner);
                    break;
                case "5":
                    generateAwardParticipationReport(conn, scanner);
                    break;
                case "0":
                    System.out.println("Returning to main menu...\n");
                    return;
                default:
                    System.out.println("[INVALID INPUT] Please enter a number from 0 to 5.");
            }
        }
    }

    // #1 add new scholar

    public static void addNewScholar(Connection conn, Scanner scanner) {
        System.out.println("\n=== [1] ADD NEW SCHOLAR ===");

        System.out.print("Search existing scholars first before creating? (Y/N): ");
        if ("Y".equalsIgnoreCase(scanner.nextLine().trim())) {
            searchAndViewScholars(conn, scanner);
            System.out.print("Proceed with adding a new scholar? (Y/N): ");
            if (!"Y".equalsIgnoreCase(scanner.nextLine().trim())) {
                System.out.println("Cancelled scholar creation.\n");
                return;
            }
        }

        System.out.println("(Type 'CANCEL' at any prompt to return to the menu)\n");

        while (true) {
            // 1. show all valid colleges
            if (!displayAvailableColleges(conn)) {
                return;
            }

            // 2. user input
            String studno = promptInput(scanner, "Student Number (studno, max 12 chars): ");
            if (isCancelled(studno)) return;

            String fullname = promptInput(scanner, "Full Name (fullname, max 100 chars): ");
            if (isCancelled(fullname)) return;

            if (!confirmDespiteSimilarNames(conn, scanner, fullname)) {
                System.out.println("Cancelled scholar creation.\n");
                return;
            }

            String email = promptInput(scanner, "Email Address (email, max 120 chars): ");
            if (isCancelled(email)) return;

            String mobile = promptInput(scanner, "Mobile Number (optional, press Enter to leave blank): ");
            if (isCancelled(mobile)) return;

            String regdateStr = promptInput(scanner, "Registration Date (YYYY-MM-DD): ");
            if (isCancelled(regdateStr)) return;

            String collcode = promptInput(scanner, "College Code (collcode, e.g., CIT): ").toUpperCase();
            if (isCancelled(collcode)) return;

            String course = promptInput(scanner, "Degree Program / Course (max 100 chars): ");
            if (isCancelled(course)) return;

            // 3. double check nothing wrong
            String[] resolvedCollName = new String[1];
            List<String> errors = validateAndInsertScholar(
                    conn, studno, fullname, email, mobile, regdateStr, collcode, course, resolvedCollName
            );

            if (errors.isEmpty()) {
                System.out.println("\n[SUCCESS] Scholar '" + studno + "' (" + fullname + ") registered under "
                        + collcode + " (" + resolvedCollName[0] + ") with revno = 1.\n");
                return;
            }

            // 4. show all errors and allow for a re-run
            System.out.println("\n[VALIDATION ERROR] Scholar record was NOT saved:");
            for (String err : errors) {
                System.out.println("  - " + err);
            }
            System.out.print("\nWould you like to re-enter the details? (Y/N): ");
            String retry = scanner.nextLine().trim();
            if (!retry.equalsIgnoreCase("Y")) {
                System.out.println("Cancelled scholar creation.\n");
                return;
            }
            System.out.println();
        }
    }

    private static boolean displayAvailableColleges(Connection conn) {
        String sql = "SELECT collcode, collname FROM college ORDER BY collcode ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            System.out.println("Valid Colleges in System:");
            System.out.printf("  %-10s | %s%n", "Code", "College Name");
            System.out.println("  -----------+--------------------------------------------------");

            boolean hasRows = false;
            while (rs.next()) {
                hasRows = true;
                System.out.printf("  %-10s | %s%n",
                        rs.getString("collcode"),
                        rs.getString("collname"));
            }
            System.out.println();

            if (!hasRows) {
                System.out.println("[ERROR] No colleges exist in the database. Seed the 'college' table first.\n");
                return false;
            }
            return true;

        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to load colleges: " + e.getMessage() + "\n");
            return false;
        }
    }

    private static List<String> validateAndInsertScholar(
            Connection conn,
            String studno,
            String fullname,
            String email,
            String mobile,
            String regdateStr,
            String collcode,
            String course,
            String[] resolvedCollName) {

        List<String> errors = new ArrayList<>();

        // if not null and if within length requirements
        if (studno.isEmpty()) {
            errors.add("Student Number (studno) is required.");
        } else if (studno.length() > 12) {
            errors.add("Student Number must not exceed 12 characters.");
        }

        if (fullname.isEmpty()) {
            errors.add("Full Name (fullname) is required.");
        } else if (fullname.length() > 100) {
            errors.add("Full Name must not exceed 100 characters.");
        }

        if (email.isEmpty()) {
            errors.add("Email Address (email) is required.");
        } else if (email.length() > 120) {
            errors.add("Email Address must not exceed 120 characters.");
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            errors.add("Email Address format is invalid (expected format: user@domain.tld).");
        }

        if (!mobile.isEmpty() && mobile.length() > 24) {
            errors.add("Mobile Number must not exceed 24 characters.");
        }

        LocalDate regdate = null;
        if (regdateStr.isEmpty()) {
            errors.add("Registration Date (regdate) is required.");
        } else {
            try {
                regdate = LocalDate.parse(regdateStr);
                if (regdate.isAfter(LocalDate.now())) {
                    errors.add("Registration Date (" + regdate + ") cannot be in the future.");
                }
            } catch (DateTimeParseException e) {
                errors.add("Registration Date must be a valid calendar date in YYYY-MM-DD format.");
            }
        }

        if (collcode.isEmpty()) {
            errors.add("College Code (collcode) is required.");
        } else if (collcode.length() > 8) {
            errors.add("College Code must not exceed 8 characters.");
        }

        if (course.isEmpty()) {
            errors.add("Course is required.");
        } else if (course.length() > 100) {
            errors.add("Course must not exceed 100 characters.");
        }

        //  Database constraint & transactional save checks
        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            // Verify collcode exists in the college table and fetch its name for confirmation
            if (!collcode.isEmpty() && collcode.length() <= 8) {
                String collSql = "SELECT collname FROM college WHERE collcode = ?";
                try (PreparedStatement psColl = conn.prepareStatement(collSql)) {
                    psColl.setString(1, collcode);
                    try (ResultSet rs = psColl.executeQuery()) {
                        if (!rs.next()) {
                            errors.add("Unknown College Code '" + collcode + "'. Select one of the valid codes listed above.");
                        } else {
                            resolvedCollName[0] = rs.getString("collname");
                        }
                    }
                }
            }

            // Abort and rollback if any validation rule failed
            if (!errors.isEmpty()) {
                conn.rollback();
                return errors;
            }

            // Insert scholar with initial revno = 1
            String insertSql =
                    "INSERT INTO scholar (studno, fullname, email, mobile, regdate, collcode, course, revno) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, 1)";

            try (PreparedStatement psInsert = conn.prepareStatement(insertSql)) {
                psInsert.setString(1, studno);
                psInsert.setString(2, fullname);
                psInsert.setString(3, email);

                if (mobile.isEmpty()) {
                    psInsert.setNull(4, Types.VARCHAR);
                } else {
                    psInsert.setString(4, mobile);
                }

                psInsert.setDate(5, Date.valueOf(regdate));
                psInsert.setString(6, collcode);
                psInsert.setString(7, course);

                psInsert.executeUpdate();
            }

            conn.commit();

        } catch (SQLIntegrityConstraintViolationException e) {
            rollbackQuietly(conn);
            errors.add("Database constraint violation: " + e.getMessage());
        } catch (SQLException e) {
            rollbackQuietly(conn);
            errors.add("Database error while saving scholar: " + e.getMessage());
        } finally {
            try {
                conn.setAutoCommit(originalAutoCommit);
            } catch (SQLException ignored) {
            }
        }

        return errors;
    }

    // Lists scholars with similar names; returns false if the user decides not to continue
    private static boolean confirmDespiteSimilarNames(Connection conn, Scanner scanner, String fullname) {
        String sql = "SELECT studno, fullname, collcode, course FROM scholar " +
                "WHERE LOWER(fullname) LIKE ? ORDER BY fullname, studno";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "%" + fullname.toLowerCase() + "%");
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.isBeforeFirst()) return true;

                System.out.println("\n[SIMILAR NAMES FOUND] Please check these are not the same person:");
                while (rs.next()) {
                    System.out.printf("  %-12s | %-26s | %-8s | %s%n",
                            rs.getString("studno"), rs.getString("fullname"),
                            rs.getString("collcode"), rs.getString("course"));
                }
                System.out.print("Continue registering a new scholar anyway? (Y/N): ");
                return scanner.nextLine().trim().equalsIgnoreCase("Y");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Could not check similar names: " + e.getMessage());
            return true;
        }
    }

    // #2 search and view scholar
    public static void searchAndViewScholars(Connection conn, Scanner scanner) {
        while (true) {
            System.out.println("\n=== [2] SEARCH / VIEW SCHOLARS ===");
            System.out.println("  [1] Quick Search (matches studno, name, email, mobile, college, or course)");
            System.out.println("  [2] Search by Specific Field");
            System.out.println("  [3] List All Scholars");
            System.out.println("  [0] Back to Module 1 Menu");
            System.out.print("Select search mode (0-3): ");

            String mode = scanner.nextLine().trim();
            if ("0".equals(mode)) {
                return;
            }

            String baseSql =
                    "SELECT s.studno, s.fullname, s.email, s.mobile, s.regdate, " +
                            "       s.collcode, c.collname, s.course, s.revno " +
                            "FROM scholar s " +
                            "INNER JOIN college c ON s.collcode = c.collcode ";

            String sql;
            List<String> params = new ArrayList<>();
            String criteriaDescription;

            switch (mode) {
                case "1": {
                    String keyword = promptInput(scanner, "Enter search keyword (or 'CANCEL'): ");
                    if (isCancelled(keyword)) return;
                    if (keyword.isEmpty()) {
                        System.out.println("[INVALID INPUT] Search keyword cannot be blank.");
                        continue;
                    }

                    String pattern = "%" + keyword.toLowerCase() + "%";
                    sql = baseSql +
                            "WHERE LOWER(s.studno) LIKE ? " +
                            "   OR LOWER(s.fullname) LIKE ? " +
                            "   OR LOWER(s.email) LIKE ? " +
                            "   OR LOWER(COALESCE(s.mobile, '')) LIKE ? " +
                            "   OR LOWER(s.collcode) LIKE ? " +
                            "   OR LOWER(c.collname) LIKE ? " +
                            "   OR LOWER(s.course) LIKE ? " +
                            "ORDER BY s.fullname ASC, s.studno ASC";

                    for (int i = 0; i < 7; i++) {
                        params.add(pattern);
                    }
                    criteriaDescription = "keyword \"" + keyword + "\" across all profile fields";
                    break;
                }
                case "2": {
                    System.out.println("\nSearchable Fields:");
                    System.out.println("  [1] Student Number (studno)");
                    System.out.println("  [2] Full Name (fullname)");
                    System.out.println("  [3] Email Address (email)");
                    System.out.println("  [4] Mobile Number (mobile)");
                    System.out.println("  [5] College Code (collcode)");
                    System.out.println("  [6] College Name (collname)");
                    System.out.println("  [7] Degree Program / Course (course)");
                    System.out.print("Choose field (1-7): ");
                    String fieldChoice = scanner.nextLine().trim();

                    String columnExpr;
                    String fieldLabel;
                    switch (fieldChoice) {
                        case "1": columnExpr = "LOWER(s.studno)"; fieldLabel = "Student Number"; break;
                        case "2": columnExpr = "LOWER(s.fullname)"; fieldLabel = "Full Name"; break;
                        case "3": columnExpr = "LOWER(s.email)"; fieldLabel = "Email"; break;
                        case "4": columnExpr = "LOWER(COALESCE(s.mobile, ''))"; fieldLabel = "Mobile"; break;
                        case "5": columnExpr = "LOWER(s.collcode)"; fieldLabel = "College Code"; break;
                        case "6": columnExpr = "LOWER(c.collname)"; fieldLabel = "College Name"; break;
                        case "7": columnExpr = "LOWER(s.course)"; fieldLabel = "Course"; break;
                        default:
                            System.out.println("[INVALID INPUT] Please select a valid field option (1-7).");
                            continue;
                    }

                    String value = promptInput(scanner, "Enter " + fieldLabel + " to search (or 'CANCEL'): ");
                    if (isCancelled(value)) return;
                    if (value.isEmpty()) {
                        System.out.println("[INVALID INPUT] Search value cannot be blank.");
                        continue;
                    }

                    sql = baseSql + "WHERE " + columnExpr + " LIKE ? ORDER BY s.fullname ASC, s.studno ASC";
                    params.add("%" + value.toLowerCase() + "%");
                    criteriaDescription = fieldLabel + " containing \"" + value + "\"";
                    break;
                }
                case "3": {
                    sql = baseSql + "ORDER BY s.fullname ASC, s.studno ASC";
                    criteriaDescription = "all registered scholars";
                    break;
                }
                default:
                    System.out.println("[INVALID INPUT] Please enter a number from 0 to 3.");
                    continue;
            }

            executeScholarSearch(conn, scanner, sql, params, criteriaDescription);
        }
    }

    // #3 - scholar search
    private static void executeScholarSearch(
            Connection conn,
            Scanner scanner,
            String sql,
            List<String> params,
            String criteriaDescription) {

        List<String> matchedStudnos = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("\nSearch Results (" + criteriaDescription + "):");
                System.out.printf("  %-12s | %-26s | %-8s | %-24s | %-30s | %s%n",
                        "StudNo", "Full Name", "College", "College Name", "Course", "Email / Mobile");
                System.out.println("  -------------+----------------------------+----------+--------------------------+--------------------------------+----------------------------------");

                while (rs.next()) {
                    String studno = rs.getString("studno");
                    String fullname = rs.getString("fullname");
                    String collcode = rs.getString("collcode");
                    String collname = rs.getString("collname");
                    String course = rs.getString("course");
                    String email = rs.getString("email");
                    String mobile = rs.getString("mobile");

                    matchedStudnos.add(studno);

                    String contact = email + (mobile != null && !mobile.isEmpty() ? " / " + mobile : "");
                    System.out.printf("  %-12s | %-26s | %-8s | %-24s | %-30s | %s%n",
                            studno,
                            truncateText(fullname, 26),
                            collcode,
                            truncateText(collname, 24),
                            truncateText(course, 30),
                            contact);
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Search failed: " + e.getMessage() + "\n");
            return;
        }

        // Clear explanation when no records match
        if (matchedStudnos.isEmpty()) {
            System.out.println("  (No matching records found)");
            System.out.println("\n[NO RESULTS] No scholars matched " + criteriaDescription + ".");
            System.out.println("Tip: Check spelling, try a partial keyword, or verify the scholar has been registered.\n");
            return;
        }

        System.out.println("\nTotal matching scholar(s): " + matchedStudnos.size());

        // Single match -> display full profile and linked awards immediately
        if (matchedStudnos.size() == 1) {
            displayScholarFullProfile(conn, matchedStudnos.get(0));
            return;
        }

        // Multiple matches -> keep every record individually selectable by studno
        while (true) {
            System.out.print("Enter the Student Number (studno) from the list above to view full profile & awards (or '0' to go back): ");
            String selectedStudno = scanner.nextLine().trim();

            if ("0".equals(selectedStudno)) {
                return;
            }

            if (matchedStudnos.contains(selectedStudno)) {
                displayScholarFullProfile(conn, selectedStudno);
                System.out.print("View another scholar from this search list? (Y/N): ");
                if (!"Y".equalsIgnoreCase(scanner.nextLine().trim())) {
                    return;
                }
            } else {
                System.out.println("[INVALID SELECTION] '" + selectedStudno + "' is not in the matched list above. Enter an exact Student Number.");
            }
        }
    }

    // shows everything
    private static boolean displayScholarFullProfile(Connection conn, String studno) {
        String profileSql =
                "SELECT s.studno, s.fullname, s.email, s.mobile, s.regdate, " +
                        "       s.collcode, c.collname, s.course, s.revno " +
                        "FROM scholar s " +
                        "INNER JOIN college c ON s.collcode = c.collcode " +
                        "WHERE s.studno = ?";

        try (PreparedStatement ps = conn.prepareStatement(profileSql)) {
            ps.setString(1, studno);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("\n[NOT FOUND] Scholar '" + studno + "' does not exist in the database.\n");
                    return false;
                }

                String mobile = rs.getString("mobile");
                System.out.println("\n-------------------------------------------------------");
                System.out.println("  SCHOLAR FULL PROFILE");
                System.out.println("-------------------------------------------------------");
                System.out.println("  Student Number (studno) : " + rs.getString("studno"));
                System.out.println("  Full Name (fullname)    : " + rs.getString("fullname"));
                System.out.println("  Email Address (email)   : " + rs.getString("email"));
                System.out.println("  Mobile Number (mobile)  : " + (mobile != null ? mobile : "(None)"));
                System.out.println("  Registration Date       : " + rs.getDate("regdate"));
                System.out.println("  College Code (collcode) : " + rs.getString("collcode"));
                System.out.println("  College Name (collname) : " + rs.getString("collname"));
                System.out.println("  Degree / Course         : " + rs.getString("course"));
                System.out.println("  Revision No. (revno)    : " + rs.getInt("revno"));
                System.out.println("-------------------------------------------------------");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to load scholar profile: " + e.getMessage() + "\n");
            return false;
        }

        // Load linked award references
        String awardsSql =
                "SELECT awardno, progcode, awarddt, status " +
                        "FROM award " +
                        "WHERE studno = ? " +
                        "ORDER BY awarddt DESC, awardno ASC";

        try (PreparedStatement psAwards = conn.prepareStatement(awardsSql)) {
            psAwards.setString(1, studno);

            try (ResultSet rsAwards = psAwards.executeQuery()) {
                System.out.println("  LINKED SCHOLARSHIP AWARDS");
                System.out.println("-------------------------------------------------------");
                System.out.printf("  %-14s | %-12s | %-12s | %s%n",
                        "Award No.", "Program Code", "Award Date", "Status");
                System.out.println("  ---------------+--------------+--------------+------------");

                boolean hasAwards = false;
                while (rsAwards.next()) {
                    hasAwards = true;
                    System.out.printf("  %-14s | %-12s | %-12s | %s%n",
                            rsAwards.getString("awardno"),
                            rsAwards.getString("progcode"),
                            rsAwards.getDate("awarddt"),
                            rsAwards.getString("status"));
                }

                if (!hasAwards) {
                    System.out.println("  (No scholarship awards linked to this scholar)");
                }
                System.out.println("-------------------------------------------------------\n");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to load linked awards: " + e.getMessage() + "\n");
        }

        return true;
    }

    private static String truncateText(String text, int maxLen) {
        if (text == null) return "";
        if (text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }

    public static void updateScholarAndCollege(Connection conn, Scanner scanner) {
        while (true) {
            System.out.println("\n=== [3] UPDATE SCHOLAR PROFILE / COLLEGE ===");
            System.out.println("  [1] Update a Scholar's Profile");
            System.out.println("  [2] Update a College's Shared Name");
            System.out.println("  [0] Back to Module 1 Menu");
            System.out.print("Select update option (0-2): ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1":
                    updateScholarProfile(conn, scanner);
                    break;
                case "2":
                    updateCollegeName(conn, scanner);
                    break;
                case "0":
                    return;
                default:
                    System.out.println("[INVALID INPUT] Please enter 0, 1, or 2.");
            }
        }
    }

    // update something on scholar profile
    private static void updateScholarProfile(Connection conn, Scanner scanner) {
        System.out.println("\n--- Update Scholar Profile ---");
        String studno = promptInput(scanner, "Enter Student Number (studno) to edit (or 'CANCEL'): ");
        if (isCancelled(studno)) return;
        if (studno.isEmpty()) {
            System.out.println("[INVALID INPUT] Student Number cannot be blank.\n");
            return;
        }

        // Load current scholar record + revision number
        String loadSql =
                "SELECT s.studno, s.fullname, s.email, s.mobile, s.regdate, " +
                        "       s.collcode, c.collname, s.course, s.revno " +
                        "FROM scholar s " +
                        "INNER JOIN college c ON s.collcode = c.collcode " +
                        "WHERE s.studno = ?";

        String curFullname;
        String curEmail;
        String curMobile;
        LocalDate curRegdate;
        String curCollcode;
        String curCollname;
        String curCourse;
        int loadedRevno;

        try (PreparedStatement ps = conn.prepareStatement(loadSql)) {
            ps.setString(1, studno);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("[NOT FOUND] No scholar found with Student Number '" + studno + "'.\n");
                    return;
                }
                curFullname = rs.getString("fullname");
                curEmail = rs.getString("email");
                curMobile = rs.getString("mobile");
                curRegdate = rs.getDate("regdate").toLocalDate();
                curCollcode = rs.getString("collcode");
                curCollname = rs.getString("collname");
                curCourse = rs.getString("course");
                loadedRevno = rs.getInt("revno");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to load scholar record: " + e.getMessage() + "\n");
            return;
        }

        while (true) {
            System.out.println("\nCurrent Scholar Profile (studno is LOCKED):");
            System.out.println("  Student Number (LOCKED) : " + studno);
            System.out.println("  Current Revision (revno): " + loadedRevno);
            System.out.println("  [1] Full Name           : " + curFullname);
            System.out.println("  [2] Email Address       : " + curEmail);
            System.out.println("  [3] Mobile Number       : " + (curMobile != null ? curMobile : "(None)"));
            System.out.println("  [4] Registration Date   : " + curRegdate);
            System.out.println("  [5] College             : " + curCollcode + " (" + curCollname + ")");
            System.out.println("  [6] Degree / Course     : " + curCourse);
            System.out.println("\nInstructions: Press Enter to keep current value, or type 'CANCEL' to abort.\n");

            String inFullname = promptInput(scanner, "New Full Name [" + curFullname + "]: ");
            if (isCancelled(inFullname)) return;
            String newFullname = inFullname.isEmpty() ? curFullname : inFullname;

            String inEmail = promptInput(scanner, "New Email Address [" + curEmail + "]: ");
            if (isCancelled(inEmail)) return;
            String newEmail = inEmail.isEmpty() ? curEmail : inEmail;

            String mobileDisplay = (curMobile != null ? curMobile : "None");
            String inMobile = promptInput(scanner, "New Mobile Number [" + mobileDisplay + "] (type 'CLEAR' to set blank): ");
            if (isCancelled(inMobile)) return;
            String newMobile;
            if (inMobile.isEmpty()) {
                newMobile = curMobile;
            } else if ("CLEAR".equalsIgnoreCase(inMobile)) {
                newMobile = null;
            } else {
                newMobile = inMobile;
            }

            String inRegdate = promptInput(scanner, "New Registration Date YYYY-MM-DD [" + curRegdate + "]: ");
            if (isCancelled(inRegdate)) return;
            String newRegdateStr = inRegdate.isEmpty() ? curRegdate.toString() : inRegdate;

            System.out.println();
            if (!displayAvailableColleges(conn)) {
                return;
            }
            String inCollcode = promptInput(scanner, "New College Code [" + curCollcode + "]: ").toUpperCase();
            if (isCancelled(inCollcode)) return;
            String newCollcode = inCollcode.isEmpty() ? curCollcode : inCollcode;

            String inCourse = promptInput(scanner, "New Degree / Course [" + curCourse + "]: ");
            if (isCancelled(inCourse)) return;
            String newCourse = inCourse.isEmpty() ? curCourse : inCourse;

            // Check if any field actually changed
            boolean unchanged = curFullname.equals(newFullname)
                    && curEmail.equals(newEmail)
                    && equalsNullable(curMobile, newMobile)
                    && curRegdate.toString().equals(newRegdateStr)
                    && curCollcode.equals(newCollcode)
                    && curCourse.equals(newCourse);

            if (unchanged) {
                System.out.println("\n[NO CHANGES] No fields were modified; record remains at revno = " + loadedRevno + ".\n");
                return;
            }

            List<String> errors = validateAndSaveScholarUpdate(
                    conn, studno, loadedRevno, newFullname, newEmail, newMobile, newRegdateStr, newCollcode, newCourse
            );

            if (errors.isEmpty()) {
                System.out.println("\n[SUCCESS] Scholar '" + studno + "' updated (revno "
                        + loadedRevno + " -> " + (loadedRevno + 1) + ").");
                System.out.println("          Historical award and disbursement records were preserved unchanged.\n");
                return;
            }

            System.out.println("\n[UPDATE REJECTED] Changes were NOT saved:");
            for (String err : errors) {
                System.out.println("  - " + err);
            }

            // If concurrency conflict occurred, force reload rather than retrying stale state
            if (errors.size() == 1 && errors.get(0).startsWith("CONCURRENCY CONFLICT:")) {
                System.out.println("Please reload the scholar record from the menu to view the latest data.\n");
                return;
            }

            System.out.print("\nWould you like to re-enter your edits? (Y/N): ");
            if (!"Y".equalsIgnoreCase(scanner.nextLine().trim())) {
                System.out.println("Cancelled scholar update.\n");
                return;
            }
        }
    }

    private static List<String> validateAndSaveScholarUpdate(
            Connection conn,
            String studno,
            int expectedRevno,
            String fullname,
            String email,
            String mobile,
            String regdateStr,
            String collcode,
            String course) {

        List<String> errors = new ArrayList<>();

        if (fullname.isEmpty()) {
            errors.add("Full Name (fullname) is required.");
        } else if (fullname.length() > 100) {
            errors.add("Full Name must not exceed 100 characters.");
        }

        if (email.isEmpty()) {
            errors.add("Email Address (email) is required.");
        } else if (email.length() > 120) {
            errors.add("Email Address must not exceed 120 characters.");
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            errors.add("Email Address format is invalid (expected format: user@domain.tld).");
        }

        if (mobile != null && mobile.length() > 24) {
            errors.add("Mobile Number must not exceed 24 characters.");
        }

        LocalDate regdate = null;
        if (regdateStr.isEmpty()) {
            errors.add("Registration Date (regdate) is required.");
        } else {
            try {
                regdate = LocalDate.parse(regdateStr);
                if (regdate.isAfter(LocalDate.now())) {
                    errors.add("Registration Date (" + regdate + ") cannot be in the future.");
                }
            } catch (DateTimeParseException e) {
                errors.add("Registration Date must be a valid calendar date in YYYY-MM-DD format.");
            }
        }

        if (collcode.isEmpty()) {
            errors.add("College Code (collcode) is required.");
        } else if (collcode.length() > 8) {
            errors.add("College Code must not exceed 8 characters.");
        }

        if (course.isEmpty()) {
            errors.add("Course is required.");
        } else if (course.length() > 100) {
            errors.add("Course must not exceed 100 characters.");
        }

        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);


            // Verify collcode exists in college table
            if (!collcode.isEmpty() && collcode.length() <= 8) {
                String collSql = "SELECT 1 FROM college WHERE collcode = ?";
                try (PreparedStatement psColl = conn.prepareStatement(collSql)) {
                    psColl.setString(1, collcode);
                    try (ResultSet rs = psColl.executeQuery()) {
                        if (!rs.next()) {
                            errors.add("Unknown College Code '" + collcode + "'. Select a valid college listed above.");
                        }
                    }
                }
            }

            // Enforce regdate <= MIN(award.awarddt) across all awards of this scholar
            if (regdate != null) {
                String minAwardSql = "SELECT MIN(awarddt) AS earliest_award FROM award WHERE studno = ?";
                try (PreparedStatement psAward = conn.prepareStatement(minAwardSql)) {
                    psAward.setString(1, studno);
                    try (ResultSet rs = psAward.executeQuery()) {
                        if (rs.next()) {
                            Date earliestSqlDate = rs.getDate("earliest_award");
                            if (earliestSqlDate != null) {
                                LocalDate earliestAwardDate = earliestSqlDate.toLocalDate();
                                if (regdate.isAfter(earliestAwardDate)) {
                                    errors.add("Registration Date (" + regdate
                                            + ") cannot be later than the scholar's earliest award date ("
                                            + earliestAwardDate + ").");
                                }
                            }
                        }
                    }
                }
            }

            if (!errors.isEmpty()) {
                conn.rollback();
                return errors;
            }

            // matches both studno AND loaded revno
            String updateSql =
                    "UPDATE scholar " +
                            "SET fullname = ?, email = ?, mobile = ?, regdate = ?, " +
                            "    collcode = ?, course = ?, revno = revno + 1 " +
                            "WHERE studno = ? AND revno = ?";

            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setString(1, fullname);
                psUpdate.setString(2, email);

                if (mobile == null || mobile.isEmpty()) {
                    psUpdate.setNull(3, Types.VARCHAR);
                } else {
                    psUpdate.setString(3, mobile);
                }

                psUpdate.setDate(4, Date.valueOf(regdate));
                psUpdate.setString(5, collcode);
                psUpdate.setString(6, course);
                psUpdate.setString(7, studno);
                psUpdate.setInt(8, expectedRevno);

                int rowsUpdated = psUpdate.executeUpdate();
                if (rowsUpdated == 0) {
                    conn.rollback();
                    errors.add("CONCURRENCY CONFLICT: Another user modified or deleted scholar '"
                            + studno + "' after you loaded it (expected revno = " + expectedRevno + ").");
                    return errors;
                }
            }

            conn.commit();

        } catch (SQLException e) {
            rollbackQuietly(conn);
            errors.add("Database error while updating scholar: " + e.getMessage());
        } finally {
            try {
                conn.setAutoCommit(originalAutoCommit);
            } catch (SQLException ignored) {
            }
        }

        return errors;
    }

    // update college name
    private static void updateCollegeName(Connection conn, Scanner scanner) {
        System.out.println("\n--- Update Shared College Name ---");
        if (!displayAvailableColleges(conn)) {
            return;
        }

        String collcode = promptInput(scanner, "Enter College Code (collcode) to update (or 'CANCEL'): ").toUpperCase();
        if (isCancelled(collcode)) return;
        if (collcode.isEmpty()) {
            System.out.println("[INVALID INPUT] College Code cannot be blank.\n");
            return;
        }

        String currentCollname;
        int linkedScholars = 0;

        String checkSql =
                "SELECT c.collname, COUNT(s.studno) AS scholar_count " +
                        "FROM college c " +
                        "LEFT JOIN scholar s ON c.collcode = s.collcode " +
                        "WHERE c.collcode = ? " +
                        "GROUP BY c.collcode, c.collname";

        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, collcode);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("[NOT FOUND] College Code '" + collcode + "' does not exist.\n");
                    return;
                }
                currentCollname = rs.getString("collname");
                linkedScholars = rs.getInt("scholar_count");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to load college details: " + e.getMessage() + "\n");
            return;
        }

        System.out.println("  College Code (LOCKED) : " + collcode);
        System.out.println("  Current College Name  : " + currentCollname);
        System.out.println("  Linked Scholars       : " + linkedScholars + " scholar(s) share this college");

        String newCollname = promptInput(scanner, "Enter New College Name (max 100 chars, or 'CANCEL'): ");
        if (isCancelled(newCollname)) return;

        if (newCollname.isEmpty()) {
            System.out.println("[VALIDATION ERROR] College Name cannot be blank.\n");
            return;
        }
        if (newCollname.length() > 100) {
            System.out.println("[VALIDATION ERROR] College Name must not exceed 100 characters.\n");
            return;
        }
        if (currentCollname.equals(newCollname)) {
            System.out.println("[NO CHANGES] College Name is already \"" + currentCollname + "\".\n");
            return;
        }

        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            String updateSql = "UPDATE college SET collname = ? WHERE collcode = ?";
            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setString(1, newCollname);
                psUpdate.setString(2, collcode);
                psUpdate.executeUpdate();
            }

            conn.commit();
            System.out.println("\n[SUCCESS] College '" + collcode + "' renamed to \"" + newCollname + "\".");
            System.out.println("          All " + linkedScholars + " scholar(s) under " + collcode
                    + " now reflect this updated college name.\n");

        } catch (SQLException e) {
            rollbackQuietly(conn);
            System.out.println("[DB ERROR] Failed to update college name: " + e.getMessage() + "\n");
        } finally {
            try {
                conn.setAutoCommit(originalAutoCommit);
            } catch (SQLException ignored) {
            }
        }
    }

    private static boolean equalsNullable(String a, String b) {
        if (a == null) return b == null;
        return a.equals(b);
    }

    // #4 - delete scholar
    public static void deleteScholar(Connection conn, Scanner scanner) {
        System.out.println("\n=== [4] DELETE ERRONEOUS SCHOLAR ===");
        String studno = promptInput(scanner, "Enter Student Number (studno) to delete (or 'CANCEL'): ");
        if (isCancelled(studno)) return;
        if (studno.isEmpty()) {
            System.out.println("[INVALID INPUT] Student Number cannot be blank.\n");
            return;
        }

        // 1. Load and display full scholar profile + any linked awards
        if (!displayScholarFullProfile(conn, studno)) {
            return;
        }

        // 2. Check linked award count across ALL statuses (Active, Completed, Cancelled)
        int totalAwards = 0;
        String countAwardsSql = "SELECT COUNT(*) AS award_count FROM award WHERE studno = ?";
        try (PreparedStatement ps = conn.prepareStatement(countAwardsSql)) {
            ps.setString(1, studno);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    totalAwards = rs.getInt("award_count");
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to verify scholar award history: " + e.getMessage() + "\n");
            return;
        }

        // 3. Strictly block deletion if ANY award exists (even Completed or Cancelled)
        if (totalAwards > 0) {
            System.out.println("[DELETION BLOCKED] Scholar '" + studno + "' has " + totalAwards
                    + " linked scholarship award record(s).");
            System.out.println("Scholars with any award history (including Completed or Cancelled awards)");
            System.out.println("cannot be deleted\n");
            return;
        }

        // 4. Require explicit confirmation for award-free scholars
        System.out.println("[ELIGIBLE FOR DELETION] Scholar '" + studno + "' has 0 linked awards.");
        System.out.println("WARNING: This will permanently delete the scholar record from the database.");
        System.out.print("Type 'DELETE' to permanently delete scholar '" + studno + "' (or anything else to cancel): ");
        String confirmation = scanner.nextLine().trim();

        if (!"DELETE".equals(confirmation)) {
            System.out.println("Deletion cancelled. Scholar '" + studno + "' was NOT deleted.\n");
            return;
        }

        // 5. Execute transactional delete with save-time award re-check
        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            // Re-verify inside transaction in case an award was added during confirmation
            try (PreparedStatement psRecheck = conn.prepareStatement(countAwardsSql)) {
                psRecheck.setString(1, studno);
                try (ResultSet rs = psRecheck.executeQuery()) {
                    if (rs.next() && rs.getInt("award_count") > 0) {
                        conn.rollback();
                        System.out.println("[DELETION BLOCKED] A scholarship award was just linked to '"
                                + studno + "'. Deletion aborted.\n");
                        return;
                    }
                }
            }

            String deleteSql = "DELETE FROM scholar WHERE studno = ?";
            try (PreparedStatement psDelete = conn.prepareStatement(deleteSql)) {
                psDelete.setString(1, studno);
                int rowsDeleted = psDelete.executeUpdate();

                if (rowsDeleted == 0) {
                    conn.rollback();
                    System.out.println("[NOT FOUND] Scholar '" + studno + "' was already removed.\n");
                    return;
                }
            }

            conn.commit();
            System.out.println("\n[SUCCESS] Erroneous scholar '" + studno + "' has been permanently deleted.\n");

        } catch (SQLIntegrityConstraintViolationException e) {
            rollbackQuietly(conn);
            System.out.println("[DELETION BLOCKED] Foreign key constraint prevented deletion: " + e.getMessage() + "\n");
        } catch (SQLException e) {
            rollbackQuietly(conn);
            System.out.println("[DB ERROR] Failed to delete scholar: " + e.getMessage() + "\n");
        } finally {
            try {
                conn.setAutoCommit(originalAutoCommit);
            } catch (SQLException ignored) {
            }
        }
    }

    // #5 - generate report
    public static void generateAwardParticipationReport(Connection conn, Scanner scanner) {
        System.out.println("\n=== [5] REPORT 1: SCHOLAR AWARD PARTICIPATION ===");
        System.out.println("Press Enter to accept defaults, or type 'CANCEL' at any prompt to return.\n");

        // 1. Date Range Inputs (Default: 2025-01-01 to 2025-12-31, inclusive)
        LocalDate startDate, endDate;
        while (true) {
            String s = promptInput(scanner, "Start Date YYYY-MM-DD [default: 2025-01-01]: ");
            if (isCancelled(s)) return;
            String e = promptInput(scanner, "End Date YYYY-MM-DD   [default: 2025-12-31]: ");
            if (isCancelled(e)) return;
            try {
                startDate = s.isEmpty() ? LocalDate.of(2025, 1, 1) : LocalDate.parse(s);
                endDate = e.isEmpty() ? LocalDate.of(2025, 12, 31) : LocalDate.parse(e);
            } catch (DateTimeParseException ex) {
                System.out.println("[INVALID INPUT] Dates must be valid, in YYYY-MM-DD format.");
                continue;
            }
            if (startDate.isAfter(endDate)) {
                System.out.println("[INVALID RANGE] End Date cannot be earlier than Start Date.");
                continue;
            }
            break;
        }

        // 2. Optional Scholar & College Filters (blank = no restriction)
        String filterStudno = promptInput(scanner, "Filter by Student Number (exact studno, optional): ");
        if (isCancelled(filterStudno)) return;

        String filterFullname = promptInput(scanner, "Filter by Full Name (partial fullname, optional): ");
        if (isCancelled(filterFullname)) return;

        if (!displayAvailableColleges(conn)) return;
        String filterCollcode;
        while (true) {
            filterCollcode = promptInput(scanner, "Filter by College Code (Enter = all): ");
            if (isCancelled(filterCollcode)) return;
            if (filterCollcode.isEmpty() || collegeExists(conn, filterCollcode.toUpperCase())) break;
            System.out.println("[INVALID INPUT] Unknown college code. Pick one from the list above.");
        }

        // 3. Minimum Award Count Threshold (non-negative integer, default = 0)
        int minAwardCount;
        while (true) {
            String minInput = promptInput(scanner, "Minimum Award Count (>= 0) [default: 0]: ");
            if (isCancelled(minInput)) return;
            if (minInput.isEmpty()) {
                minAwardCount = 0;
                break;
            }
            try {
                minAwardCount = Integer.parseInt(minInput);
                if (minAwardCount < 0) {
                    System.out.println("[INVALID INPUT] Minimum Award Count must be 0 or greater.");
                    continue;
                }
                break;
            } catch (NumberFormatException e) {
                System.out.println("[INVALID INPUT] Please enter a valid non-negative whole number.");
            }
        }

        StringBuilder sql = new StringBuilder();
        sql.append("SELECT s.studno, s.fullname, s.collcode, c.collname, ");
        sql.append("       COUNT(a.awardno) AS qualifying_award_count, ");
        sql.append("       COUNT(DISTINCT a.progcode) AS distinct_program_count ");
        sql.append("FROM scholar s ");
        sql.append("INNER JOIN college c ON s.collcode = c.collcode ");
        sql.append("LEFT JOIN award a ");
        sql.append("       ON s.studno = a.studno ");
        sql.append("      AND a.awarddt BETWEEN ? AND ? ");
        sql.append("WHERE s.regdate <= ? ");

        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(startDate));
        params.add(Date.valueOf(endDate));
        params.add(Date.valueOf(endDate));

        List<String> activeFilterLabels = new ArrayList<>();

        // Exact match for studno
        if (!filterStudno.isEmpty()) {
            sql.append("  AND UPPER(s.studno) = ? ");
            params.add(filterStudno.toUpperCase());
            activeFilterLabels.add("studno=\"" + filterStudno.toUpperCase() + "\"");
        }

        // Partial match for fullname (with % and _ wildcards escaped)
        if (!filterFullname.isEmpty()) {
            String escapedName = filterFullname.toLowerCase()
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
            sql.append("  AND LOWER(s.fullname) LIKE ? ESCAPE '\\\\' ");
            params.add("%" + escapedName + "%");
            activeFilterLabels.add("fullname=\"" + filterFullname + "\"");
        }

        // Exact match for collcode
        if (!filterCollcode.isEmpty()) {
            sql.append("  AND UPPER(s.collcode) = ? ");
            params.add(filterCollcode.toUpperCase());
            activeFilterLabels.add("collcode=\"" + filterCollcode.toUpperCase() + "\"");
        }

        sql.append("GROUP BY s.studno, s.fullname, s.collcode, c.collname ");
        sql.append("HAVING COUNT(a.awardno) >= ? ");
        params.add(minAwardCount);

        sql.append("ORDER BY qualifying_award_count DESC, s.studno ASC");

        String filterSummary = activeFilterLabels.isEmpty()
                ? "None"
                : String.join(", ", activeFilterLabels);

        // 5. Execute query and print formatted report
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof Date) {
                    ps.setDate(i + 1, (Date) p);
                } else if (p instanceof Integer) {
                    ps.setInt(i + 1, (Integer) p);
                } else {
                    ps.setString(i + 1, p.toString());
                }
            }

            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("\n=========================================================================================================");
                System.out.println("  REPORT 1: SCHOLAR AWARD PARTICIPATION");
                System.out.println("---------------------------------------------------------------------------------------------------------");
                System.out.println("  Responsible Member  : Derrick Francis F. Pua");
                System.out.println("  Date Range          : " + startDate + " to " + endDate + " (Inclusive)");
                System.out.println("  Date Basis          : Award Approval Date (award.awarddt)");
                System.out.println("  Active Filters      : " + filterSummary);
                System.out.println("  Minimum Award Count : " + minAwardCount);
                System.out.println("  Interpretation Note : A count of 0 means zero approvals within "
                        + startDate + " to " + endDate + " (not zero lifetime awards).");
                System.out.println("=========================================================================================================");

                if (!rs.isBeforeFirst()) {
                    System.out.println("\n  [NO RESULTS] No eligible scholars matched the selected date range, filters, and minimum count.\n");
                    return;
                }

                System.out.printf("  %-12s | %-26s | %-8s | %-30s | %10s | %10s%n",
                        "studno", "fullname", "collcode", "collname", "Awards", "Programs");
                System.out.println("  -------------+----------------------------+----------+--------------------------------+------------+-----------");

                int rowCount = 0;
                while (rs.next()) {
                    rowCount++;
                    System.out.printf("  %-12s | %-26s | %-8s | %-30s | %10d | %10d%n",
                            rs.getString("studno"),
                            truncateText(rs.getString("fullname"), 26),
                            rs.getString("collcode"),
                            truncateText(rs.getString("collname"), 30),
                            rs.getInt("qualifying_award_count"),
                            rs.getInt("distinct_program_count"));
                }

                System.out.println("=========================================================================================================");
                System.out.println("  Total Scholars Listed: " + rowCount + "  (Awards = Qualifying Award Count; Programs = Distinct Scholarship Program Count)\n");
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Unable to generate Report 1: " + e.getMessage() + "\n");
        }
    }

    private static boolean collegeExists(Connection conn, String collcode) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM college WHERE collcode = ?")) {
            ps.setString(1, collcode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Could not check college code: " + e.getMessage());
            return false;
        }
    }

    // shared helpers

    private static String promptInput(Scanner scanner, String label) {
        System.out.print(label);
        return scanner.nextLine().trim();
    }

    private static boolean isCancelled(String input) {
        if ("CANCEL".equalsIgnoreCase(input)) {
            System.out.println("Operation cancelled.\n");
            return true;
        }
        return false;
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
        }
    }
}