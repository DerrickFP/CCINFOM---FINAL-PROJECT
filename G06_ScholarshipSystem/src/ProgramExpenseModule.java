import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Scanner;

public class ProgramExpenseModule {

    private static final String[] acad_levels = {"Undergraduate", "Graduate", "Both"};
    private static final String[] funding_type = {"FixedAllowance", "ExpenseSupport"};
    private static final String[] payment_cycles = {"Monthly", "Quarterly", "PerTerm"};
    private static final String[] doc_req = {"Receipt", "Certification", "Either"};
    private static final String[] doc_types = {"Receipt", "Certification"};
    private static final String[] exp_categories = {"Books", "Transport", "Lodging", "Internet", "Other"};


    private static class AwardInfo {
        String awardno;
        String studno;
        String fullname;
        String status;
        String progtype;
        String docreq;
        LocalDate awarddt;
        LocalDate startdt;
        LocalDate enddt;
        BigDecimal approved;
        BigDecimal itemcap;
    }


    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 2: PROGRAM & STUDY EXPENSE MANAGEMENT ---");
            System.out.println("  [1] Add New Program");
            System.out.println("  [2] Search / View Programs");
            System.out.println("  [3] Update Program / Agency Details");
            System.out.println("  [4] Delete Erroneous Program");
            System.out.println("  [5] Manage Study Expenses");
            System.out.println("  [6] Scholarship Award Approvals");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-6): ");

            String choice = scanner.nextLine().trim();

            try {
                switch (choice) {
                    case "1":
                        addProgram(scanner);
                        break;
                    case "2":
                        viewPrograms(scanner);
                        break;
                    case "3":
                        updatePrograms(scanner);
                        break;
                    case "4":
                        deletePrograms(scanner);
                        break;
                    case "5":
                        manageExpenses(scanner);
                        break;
                    case "6":
                        scholarshipAwardApprovals(scanner);
                        break;
                    case "0":
                        inModule = false;
                        break;
                    default:
                        System.out.println("Invalid choice. Please enter a number from 0 to 6.");
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }


    private static void addProgram(Scanner sc) throws SQLException {
        System.out.println("\n-- Add New Program --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            String progcode = "";
            valid = false;
            while (!valid) {
                System.out.print("Program code (max 12): ");
                progcode = sc.nextLine().trim();
                if (progcode.isEmpty() || progcode.length() > 12) {
                    System.out.println("Field is required or needs to be max of 12 characters.");
                } else if (rowExists(conn, "SELECT 1 FROM program WHERE progcode = ?", progcode)) {
                    System.out.println("That program code already exists.");
                } else {
                    valid = true;
                }
            }

            String progname = "";
            valid = false;
            while (!valid) {
                System.out.print("Program name (max 120): ");
                progname = sc.nextLine().trim();
                if (progname.isEmpty() || progname.length() > 120) {
                    System.out.println("The field is required or needs to be a max of 120 characters.");
                } else {
                    valid = true;
                }
            }

            System.out.println("\nExisting agencies:");
            Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery("SELECT agencode, agenname FROM agency ORDER BY agencode");
            while (rs.next()) {
                System.out.println("  " + rs.getString(1) + "  " + rs.getString(2));
            }
            rs.close();
            st.close();

            String agencode = "";
            valid = false;
            while (!valid) {
                System.out.print("Agency code (max 8): ");
                agencode = sc.nextLine().trim();
                if (agencode.isEmpty() || agencode.length() > 8) {
                    System.out.println("Agency code is required. It needs to be a maximum of 8 characters.");
                } else {
                    valid = true;
                }
            }

            String agenname = getOneValue(conn, "SELECT agenname FROM agency WHERE agencode = ?", agencode);
            boolean newAgency = false;
            if (agenname == null) {
                newAgency = true;
                valid = false;
                while (!valid) {
                    System.out.print("New agency - enter its name (max 120): ");
                    agenname = sc.nextLine().trim();
                    if (agenname.isEmpty() || agenname.length() > 120) {
                        System.out.println("Agency name is required (max 120 characters).");
                    } else {
                        valid = true;
                    }
                }
            } else {
                System.out.println("Using existing agency: " + agenname);
            }

            String level = "";
            System.out.println("\nAcademic coverage:");
            showChoices(conn, "levelexplanation", "level");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-3): ");
                String in = sc.nextLine().trim();
                if (in.matches("[1-3]")) {
                    level = acad_levels[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1, 2 or 3.");
                }
            }

            String progtype = "";
            System.out.println("\nSupport model:");
            System.out.println("  [1] FixedAllowance - standard amount per cycle");
            System.out.println("  [2] ExpenseSupport - approved study expenses");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-2): ");
                String in = sc.nextLine().trim();
                if (in.matches("[1-2]")) {
                    progtype = funding_type[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1 or 2.");
                }
            }

            BigDecimal baserate = null;
            String paycycle = "";
            BigDecimal itemcap = null;
            String docreq = "";

            if (progtype.equals("FixedAllowance")) {
                valid = false;
                while (!valid) {
                    System.out.print("\nBase rate per cycle (PHP): ");
                    try {
                        baserate = new BigDecimal(sc.nextLine().trim());
                        if (baserate.signum() <= 0 || baserate.scale() > 2) {
                            System.out.println("Base rate should be positive with a max of 2 decimal places.");
                        } else {
                            valid = true;
                        }
                    } catch (NumberFormatException e) {
                        System.out.println("Enter a valid number, e.g. 2500.00");
                    }
                }

                System.out.println("\nPay cycle:");
                showChoices(conn, "paycycleexplanation", "paycycle");
                valid = false;
                while (!valid) {
                    System.out.print("Choose (1-3): ");
                    String in = sc.nextLine().trim();
                    if (in.matches("[1-3]")) {
                        paycycle = payment_cycles[Integer.parseInt(in) - 1];
                        valid = true;
                    } else {
                        System.out.println("Enter either 1, 2 or 3.");
                    }
                }
            } else {
                valid = false;
                while (!valid) {
                    System.out.print("\nPer-entry ceiling (PHP): ");
                    try {
                        itemcap = new BigDecimal(sc.nextLine().trim());
                        if (itemcap.signum() <= 0 || itemcap.scale() > 2) {
                            System.out.println("Input must be positive with a max of 2 decimal places.");
                        } else {
                            valid = true;
                        }
                    } catch (NumberFormatException e) {
                        System.out.println("Invalid. Enter a valid number");
                    }
                }

                System.out.println("\nDocument requirement:");
                showChoices(conn, "docreqexplanation", "docreq");
                valid = false;
                while (!valid) {
                    System.out.print("Choose (1-3): ");
                    String in = sc.nextLine().trim();
                    if (in.matches("[1-3]")) {
                        docreq = doc_req[Integer.parseInt(in) - 1];
                        valid = true;
                    } else {
                        System.out.println("Enter either 1, 2 or 3.");
                    }
                }
            }

            conn.setAutoCommit(false);
            try {
                if (newAgency) {
                    PreparedStatement p1 = conn.prepareStatement("""
                            INSERT INTO agency (agencode, agenname) VALUES (?, ?)""");
                    p1.setString(1, agencode);
                    p1.setString(2, agenname);
                    p1.executeUpdate();
                    p1.close();
                }

                PreparedStatement p2 = conn.prepareStatement("""
                        INSERT INTO program (progcode, progname, 
                        agencode, level, progtype, active, revno) VALUES (?, ?, ?, ?, ?, 1, 1)""");
                p2.setString(1, progcode);
                p2.setString(2, progname);
                p2.setString(3, agencode);
                p2.setString(4, level);
                p2.setString(5, progtype);
                p2.executeUpdate();
                p2.close();

                if (progtype.equals("FixedAllowance")) {
                    PreparedStatement p3 = conn.prepareStatement("""
                            INSERT INTO fixedallowance (progcode, progtype, baserate, paycycle) 
                            VALUES (?, 'FixedAllowance', ?, ?)""");
                    p3.setString(1, progcode);
                    p3.setBigDecimal(2, baserate);
                    p3.setString(3, paycycle);
                    p3.executeUpdate();
                    p3.close();
                } else {
                    PreparedStatement p3 = conn.prepareStatement("""
                            INSERT INTO expensesupport (progcode, progtype, itemcap, docreq)
                            VALUES (?, 'ExpenseSupport', ?, ?)""");
                    p3.setString(1, progcode);
                    p3.setBigDecimal(2, itemcap);
                    p3.setString(3, docreq);
                    p3.executeUpdate();
                    p3.close();
                }

                conn.commit();
                System.out.println(">> Program " + progcode + " created.");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: " + e.getMessage());
            }
        } finally {
            conn.close();
        }
    }


    private static void viewPrograms(Scanner sc) throws SQLException {
        System.out.println("\n-- Search Programs (press enter key to skip) --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            System.out.print("Program code contains: ");
            String code = sc.nextLine().trim();
            System.out.print("Program name contains: ");
            String name = sc.nextLine().trim();
            System.out.print("Agency code or name contains: ");
            String agency = sc.nextLine().trim();

            String level = "";
            System.out.println("\nAcademic coverage:");
            showChoices(conn, "levelexplanation", "level");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-3, enter key = all): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-3]")) {
                    level = acad_levels[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Choose 1, 2, 3 or press the enter key.");
                }
            }

            String type = "";
            System.out.println("\nSupport model:");
            System.out.println("  [1] FixedAllowance");
            System.out.println("  [2] ExpenseSupport");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-2, enter key = all): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-2]")) {
                    type = funding_type[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1, 2 or press the enter key.");
                }
            }

            String active = "";
            System.out.println("\nActivation:  1 = can receive new awards,  0 = blocked");
            valid = false;
            while (!valid) {
                System.out.print("Enter 1 or 0, or enter key for all: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty() || in.equals("1") || in.equals("0")) {
                    active = in;
                    valid = true;
                } else {
                    System.out.println("Enter 1, 0 or the enter key.");
                }
            }

            String sql = """
                    SELECT p.progcode, p.progname, p.agencode, ag.agenname, p.level, p.progtype, p.active
                    FROM program p JOIN agency ag ON ag.agencode = p.agencode WHERE 1 = 1""";
            ArrayList<Object> params = new ArrayList<>();

            if (!code.isEmpty()) {
                sql += " AND p.progcode LIKE ?";
                params.add("%" + code + "%");
            }
            if (!name.isEmpty()) {
                sql += " AND p.progname LIKE ?";
                params.add("%" + name + "%");
            }
            if (!agency.isEmpty()) {
                sql += " AND (p.agencode LIKE ? OR ag.agenname LIKE ?)";
                params.add("%" + agency + "%");
                params.add("%" + agency + "%");
            }
            if (!level.isEmpty()) {
                sql += " AND p.level = ?";
                params.add(level);
            }
            if (!type.isEmpty()) {
                sql += " AND p.progtype = ?";
                params.add(type);
            }
            if (!active.isEmpty()) {
                sql += " AND p.active = ?";
                params.add(Integer.parseInt(active));
            }
            sql += " ORDER BY p.progname, p.progcode";

            PreparedStatement ps = conn.prepareStatement(sql);
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            ResultSet rs = ps.executeQuery();

            int count = 0;
            System.out.println();
            while (rs.next()) {
                count++;
                System.out.println(rs.getString("progcode") + " | " + rs.getString("progname")
                        + " | " + rs.getString("agencode") + " (" + rs.getString("agenname") + ")"
                        + " | " + rs.getString("level") + " | " + rs.getString("progtype")
                        + " | active=" + rs.getInt("active"));
            }
            rs.close();
            ps.close();

            if (count == 0) {
                System.out.println("No programs match those filters.");
            } else {
                System.out.println(count + " program(s) found.");
                System.out.print("Enter a program code to view details (enter key to go back): ");
                String selected = sc.nextLine().trim();
                if (!selected.isEmpty()) {
                    showProgram(conn, selected);
                }
            }
        } finally {
            conn.close();
        }
    }


    private static void showProgram(Connection conn, String progcode) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("""
                SELECT p.progcode, p.progname, p.agencode, ag.agenname, p.level, le.description AS leveldesc,
                p.progtype, p.active, p.revno, fa.baserate, fa.paycycle, pc.description AS cycledesc,
                es.itemcap, es.docreq, dr.description AS docdesc
                FROM program p
                JOIN agency ag ON ag.agencode = p.agencode
                JOIN levelexplanation le ON le.level = p.level
                LEFT JOIN fixedallowance fa ON fa.progcode = p.progcode
                LEFT JOIN paycycleexplanation pc ON pc.paycycle = fa.paycycle
                LEFT JOIN expensesupport es ON es.progcode = p.progcode
                LEFT JOIN docreqexplanation dr ON dr.docreq = es.docreq
                WHERE p.progcode = ?""");
        ps.setString(1, progcode);
        ResultSet rs = ps.executeQuery();

        if (!rs.next()) {
            System.out.println("No program with code " + progcode + ".");
        } else {
            System.out.println("\n== Program " + rs.getString("progcode") + " ==");
            System.out.println("Name     : " + rs.getString("progname"));
            System.out.println("Agency   : " + rs.getString("agencode") + " - " + rs.getString("agenname"));
            System.out.println("Coverage : " + rs.getString("level") + " (" + rs.getString("leveldesc") + ")");
            System.out.println("Model    : " + rs.getString("progtype"));
            System.out.println("Active   : " + rs.getInt("active") + "   \nRevision: " + rs.getInt("revno"));

            if (rs.getString("progtype").equals("FixedAllowance")) {
                System.out.println("Base rate: PHP " + rs.getBigDecimal("baserate"));
                System.out.println("Cycle    : " + rs.getString("paycycle") + " (" + rs.getString("cycledesc") + ")");
            } else {
                System.out.println("Item cap : PHP " + rs.getBigDecimal("itemcap"));
                System.out.println("Doc req  : " + rs.getString("docreq") + " (" + rs.getString("docdesc") + ")");
            }
        }
        rs.close();
        ps.close();

        PreparedStatement ps2 = conn.prepareStatement("""
                SELECT awardno, studno, status FROM award WHERE progcode = ? ORDER BY awardno""");
        ps2.setString(1, progcode);
        ResultSet rs2 = ps2.executeQuery();
        System.out.println("Awards under this program:");
        boolean any = false;
        while (rs2.next()) {
            any = true;
            System.out.println("  " + rs2.getString("awardno") + " | scholar " + rs2.getString("studno")
                    + " | " + rs2.getString("status"));
        }
        if (!any) {
            System.out.println("  (none)");
        }
        rs2.close();
        ps2.close();
    }


    private static void updatePrograms(Scanner sc) throws SQLException {
        System.out.println("\n-- Update Program --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            System.out.print("Program code to update: ");
            String progcode = sc.nextLine().trim();

            PreparedStatement ps = conn.prepareStatement("""
                    SELECT p.progname, p.agencode, ag.agenname, p.level, p.progtype, p.active, p.revno,
                    fa.baserate, fa.paycycle, es.itemcap, es.docreq
                    FROM program p JOIN agency ag ON ag.agencode = p.agencode
                    LEFT JOIN fixedallowance fa ON fa.progcode = p.progcode
                    LEFT JOIN expensesupport es ON es.progcode = p.progcode
                    WHERE p.progcode = ?""");
            ps.setString(1, progcode);
            ResultSet rs = ps.executeQuery();

            if (!rs.next()) {
                System.out.println("No program with code " + progcode + ".");
                rs.close();
                ps.close();
                return;
            }

            String progname = rs.getString("progname");
            String agencode = rs.getString("agencode");
            String agenname = rs.getString("agenname");
            String level = rs.getString("level");
            String progtype = rs.getString("progtype");
            int active = rs.getInt("active");
            int revno = rs.getInt("revno");
            BigDecimal baserate = rs.getBigDecimal("baserate");
            String paycycle = rs.getString("paycycle");
            BigDecimal itemcap = rs.getBigDecimal("itemcap");
            String docreq = rs.getString("docreq");
            rs.close();
            ps.close();

            showProgram(conn, progcode);
            System.out.println("\nThe program code and support model cannot be changed.");
            System.out.println("Press Enter on any question to keep the current value.");

            valid = false;
            while (!valid) {
                System.out.print("\nProgram name [" + progname + "]: ");
                String in = sc.nextLine().trim();
                if (in.length() > 120) {
                    System.out.println("Error: there is a max of 120 characters.");
                } else {
                    if (!in.isEmpty()) {
                        progname = in;
                    }
                    valid = true;
                }
            }

            String newAgencyName = "";
            valid = false;
            while (!valid) {
                System.out.print("Agency name [" + agenname + "] (changes ALL programs of agency "
                        + agencode + "): ");
                newAgencyName = sc.nextLine().trim();
                if (newAgencyName.length() > 120) {
                    System.out.println("Error: there is a max of 120 characters.");
                } else {
                    valid = true;
                }
            }

            System.out.println("\nAcademic coverage (current: " + level + "):");
            showChoices(conn, "levelexplanation", "level");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-3, press the enter key to keep): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-3]")) {
                    level = acad_levels[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter 1, 2, 3 or press the enter key.");
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("\nActivation, 1 = can receive new awards, 0 = blocked [" + active + "]: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.equals("1") || in.equals("0")) {
                    active = Integer.parseInt(in);
                    valid = true;
                } else {
                    System.out.println("Enter 1, 0 or press the enter key.");
                }
            }

            if (progtype.equals("FixedAllowance")) {
                valid = false;
                while (!valid) {
                    System.out.print("\nBase rate [" + baserate + "]: ");
                    String in = sc.nextLine().trim();
                    if (in.isEmpty()) {
                        valid = true;
                    } else {
                        try {
                            BigDecimal value = new BigDecimal(in);
                            if (value.signum() <= 0 || value.scale() > 2) {
                                System.out.println(" Value must be positive with at most 2 decimal places.");
                            } else {
                                baserate = value;
                                valid = true;
                            }
                        } catch (NumberFormatException e) {
                            System.out.println("Error: Enter a valid number.");
                        }
                    }
                }

                System.out.println("\nPay cycle (current: " + paycycle + "):");
                showChoices(conn, "paycycleexplanation", "paycycle");
                valid = false;
                while (!valid) {
                    System.out.print("Choose (1-3, enter key to keep): ");
                    String in = sc.nextLine().trim();
                    if (in.isEmpty()) {
                        valid = true;
                    } else if (in.matches("[1-3]")) {
                        paycycle = payment_cycles[Integer.parseInt(in) - 1];
                        valid = true;
                    } else {
                        System.out.println("Enter 1, 2, 3 or press enter key.");
                    }
                }
            } else {
                valid = false;
                while (!valid) {
                    System.out.print("\nPer-entry ceiling [" + itemcap + "]: ");
                    String in = sc.nextLine().trim();
                    if (in.isEmpty()) {
                        valid = true;
                    } else {
                        try {
                            BigDecimal value = new BigDecimal(in);
                            if (value.signum() <= 0 || value.scale() > 2) {
                                System.out.println("Must be positive with at most 2 decimal places.");
                            } else {
                                itemcap = value;
                                valid = true;
                            }
                        } catch (NumberFormatException e) {
                            System.out.println("Error: Enter a valid number.");
                        }
                    }
                }

                System.out.println("\nDocument requirement (current: " + docreq + "):");
                showChoices(conn, "docreqexplanation", "docreq");
                valid = false;
                while (!valid) {
                    System.out.print("Choose (1-3, enter key to keep): ");
                    String in = sc.nextLine().trim();
                    if (in.isEmpty()) {
                        valid = true;
                    } else if (in.matches("[1-3]")) {
                        docreq = doc_req[Integer.parseInt(in) - 1];
                        valid = true;
                    } else {
                        System.out.println("Enter 1, 2, 3 or press Enter.");
                    }
                }
            }

            conn.setAutoCommit(false);
            try {
                PreparedStatement p1 = conn.prepareStatement("""
                        UPDATE program SET progname = ?, level = ?, active = ?, revno = revno + 1
                        WHERE progcode = ? AND revno = ?""");
                p1.setString(1, progname);
                p1.setString(2, level);
                p1.setInt(3, active);
                p1.setString(4, progcode);
                p1.setInt(5, revno);
                int rowsChanged = p1.executeUpdate();
                p1.close();

                if (rowsChanged == 0) {
                    conn.rollback();
                    System.out.println("There is a newer version of this program. "
                            + "Please reload and try again.");
                    return;
                }

                if (!newAgencyName.isEmpty()) {
                    PreparedStatement p2 = conn.prepareStatement("""
                            UPDATE agency SET agenname = ? WHERE agencode = ?""");
                    p2.setString(1, newAgencyName);
                    p2.setString(2, agencode);
                    p2.executeUpdate();
                    p2.close();
                }

                if (progtype.equals("FixedAllowance")) {
                    PreparedStatement p3 = conn.prepareStatement("""
                            UPDATE fixedallowance SET baserate = ?, paycycle = ? WHERE progcode = ?""");
                    p3.setBigDecimal(1, baserate);
                    p3.setString(2, paycycle);
                    p3.setString(3, progcode);
                    p3.executeUpdate();
                    p3.close();
                } else {
                    PreparedStatement p3 = conn.prepareStatement("""
                            UPDATE expensesupport SET itemcap = ?, docreq = ? WHERE progcode = ?""");
                    p3.setBigDecimal(1, itemcap);
                    p3.setString(2, docreq);
                    p3.setString(3, progcode);
                    p3.executeUpdate();
                    p3.close();
                }

                conn.commit();
                System.out.println(">> Program has been updated (Revision no. " + (revno + 1) + ").");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: nothing was saved: " + e.getMessage());
            }
        } finally {
            conn.close();
        }
    }


    private static void deletePrograms(Scanner sc) throws SQLException {
        System.out.println("\n-- Delete Erroneous Program --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            System.out.print("Program code to delete: ");
            String progcode = sc.nextLine().trim();

            if (!rowExists(conn, "SELECT 1 FROM program WHERE progcode = ?", progcode)) {
                System.out.println("No program with code " + progcode + ".");
                return;
            }

            showProgram(conn, progcode);

            if (rowExists(conn, "SELECT 1 FROM award WHERE progcode = ?", progcode)) {
                System.out.println("This program already has awards. ");
                return;
            }

            System.out.print("Permanently delete program " + progcode + "? (type YES to confirm): ");
            String answer = sc.nextLine().trim();
            if (!answer.equals("YES")) {
                System.out.println("Deletion cancelled.");
                return;
            }

            conn.setAutoCommit(false);
            try {
                PreparedStatement p1 = conn.prepareStatement("DELETE FROM fixedallowance WHERE progcode = ?");
                p1.setString(1, progcode);
                p1.executeUpdate();
                p1.close();

                PreparedStatement p2 = conn.prepareStatement("DELETE FROM expensesupport WHERE progcode = ?");
                p2.setString(1, progcode);
                p2.executeUpdate();
                p2.close();

                PreparedStatement p3 = conn.prepareStatement("DELETE FROM program WHERE progcode = ?");
                p3.setString(1, progcode);
                p3.executeUpdate();
                p3.close();

                conn.commit();
                System.out.println("Program " + progcode + " has been deleted.");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: nothing was deleted: " + e.getMessage());
            }
        } finally {
            conn.close();
        }

    }


    private static void manageExpenses(Scanner sc) throws SQLException {
        boolean inMenu = true;

        while (inMenu) {
            System.out.println("\n--- STUDY EXPENSES ---");
            System.out.println("  [1] Record approved expense");
            System.out.println("  [2] Search / view expenses");
            System.out.println("  [3] Update expense");
            System.out.println("  [4] Delete erroneous expense");
            System.out.println("  [0] Back");
            System.out.print("Select an option (0-4): ");
            String choice = sc.nextLine().trim();

            if (choice.equals("1")) {
                addExpense(sc);
            } else if (choice.equals("2")) {
                searchExpenses(sc);
            } else if (choice.equals("3")) {
                updateExpense(sc);
            } else if (choice.equals("4")) {
                deleteExpense(sc);
            } else if (choice.equals("0")) {
                inMenu = false;
            } else {
                System.out.println("Invalid. Please enter a number from 0 to 4.");
            }
        }
    }


    private static AwardInfo loadAward(Connection conn, String awardno) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("""
                SELECT a.awardno, a.studno, s.fullname, a.status, a.awarddt, a.startdt, a.enddt,
                a.approved, p.progtype, es.itemcap, es.docreq
                FROM award a JOIN scholar s ON s.studno = a.studno
                JOIN program p ON p.progcode = a.progcode
                LEFT JOIN expensesupport es ON es.progcode = p.progcode
                WHERE a.awardno = ?""");
        ps.setString(1, awardno);
        ResultSet rs = ps.executeQuery();

        AwardInfo info = null;
        if (rs.next()) {
            info = new AwardInfo();
            info.awardno = rs.getString("awardno");
            info.studno = rs.getString("studno");
            info.fullname = rs.getString("fullname");
            info.status = rs.getString("status");
            info.progtype = rs.getString("progtype");
            info.docreq = rs.getString("docreq");
            info.awarddt = rs.getDate("awarddt").toLocalDate();
            info.startdt = rs.getDate("startdt").toLocalDate();
            info.enddt = rs.getDate("enddt").toLocalDate();
            info.approved = rs.getBigDecimal("approved");
            info.itemcap = rs.getBigDecimal("itemcap");
        }
        rs.close();
        ps.close();
        return info;
    }


    private static void printAwardInfo(Connection conn, AwardInfo a) throws SQLException {
        BigDecimal costs = totalCosts(conn, a.awardno, "");
        BigDecimal released = totalReleased(conn, a.awardno);

        System.out.println("\nAward " + a.awardno + " | scholar " + a.studno + " " + a.fullname
                + " | status " + a.status);
        System.out.println("Coverage          : " + a.startdt + " to " + a.enddt + " (approved " + a.awarddt + ")");
        System.out.println("Approved ceiling  : PHP " + a.approved);
        System.out.println("Approved expenses : PHP " + costs);
        System.out.println("Released so far   : PHP " + released);
        System.out.println("Remaining support : PHP " + a.approved.subtract(costs));
        System.out.println("Per-entry ceiling : PHP " + a.itemcap + "   Document requirement: " + a.docreq);
    }


    private static String checkExpense(Connection conn, AwardInfo a, LocalDate date, String costtype,
                                       String desc, String doctype, BigDecimal amount,
                                       String skipCostno) throws SQLException {
        if (!a.progtype.equals("ExpenseSupport")) {
            return "Fixed Allowance awards cannot have study expenses.";
        }
        if (date.isBefore(a.startdt) || date.isAfter(a.enddt)) {
            return "Expense date must be within the range " + a.startdt + " to " + a.enddt + ".";
        }
        if (date.isBefore(a.awarddt)) {
            return "Expense date cannot be before the award approval date (" + a.awarddt + ").";
        }
        if (date.isAfter(LocalDate.now())) {
            return "Expense date cannot be in the future.";
        }
        if (costtype.equals("Other") && desc.length() < 10) {
            return "'Other' needs a specific description (min of 10 characters).";
        }
        if (!a.docreq.equals("Either") && !a.docreq.equals(doctype)) {
            return "This program requires a " + a.docreq + ", but the user gave a " + doctype + ".";
        }
        if (amount.compareTo(a.itemcap) > 0) {
            return "Amount is above the per-entry ceiling of PHP " + a.itemcap + ".";
        }

        BigDecimal newTotal = totalCosts(conn, a.awardno, skipCostno).add(amount);
        if (newTotal.compareTo(a.approved) > 0) {
            return "Total approved expenses would go above the award ceiling of PHP " + a.approved + ".";
        }
        if (newTotal.compareTo(totalReleased(conn, a.awardno)) < 0) {
            return "Total approved expenses cannot be lower than the money already released.";
        }
        return null;
    }


    private static void addExpense(Scanner sc) throws SQLException {
        System.out.println("\n-- Record Approved Study Expense --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            System.out.println("Active Expense Support awards:");
            Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery("""
                    SELECT a.awardno, a.studno, s.fullname, p.progname, a.startdt, a.enddt, a.approved
                    FROM award a JOIN scholar s ON s.studno = a.studno
                    JOIN program p ON p.progcode = a.progcode
                    WHERE a.status = 'Active' AND p.progtype = 'ExpenseSupport' ORDER BY a.awardno""");
            int count = 0;
            while (rs.next()) {
                count++;
                System.out.println("  " + rs.getString("awardno") + " | " + rs.getString("studno") + " "
                        + rs.getString("fullname") + " | " + rs.getString("progname") + " | "
                        + rs.getDate("startdt") + " to " + rs.getDate("enddt")
                        + " | PHP " + rs.getBigDecimal("approved"));
            }
            rs.close();
            st.close();

            if (count == 0) {
                System.out.println("There are no eligible awards, so no expense can be recorded.");
                return;
            }

            System.out.print("Award reference: ");
            String awardno = sc.nextLine().trim();
            AwardInfo award = loadAward(conn, awardno);

            if (award == null || !award.status.equals("Active") || !award.progtype.equals("ExpenseSupport")) {
                System.out.println("That is not an Active Expense Support award.");
                return;
            }
            printAwardInfo(conn, award);

            String costno = "";
            valid = false;
            while (!valid) {
                System.out.print("\nCost reference (max 16): ");
                costno = sc.nextLine().trim();
                if (costno.isEmpty() || costno.length() > 16) {
                    System.out.println("This field is required (max of 16 characters).");
                } else if (rowExists(conn, "SELECT 1 FROM studycost WHERE costno = ?", costno)) {
                    System.out.println("That cost reference already exists.");
                } else {
                    valid = true;
                }
            }

            LocalDate date = null;
            valid = false;
            while (!valid) {
                System.out.print("Expense date (YYYY-MM-DD): ");
                try {
                    date = LocalDate.parse(sc.nextLine().trim());
                    valid = true;
                } catch (Exception e) {
                    System.out.println("Use the format YYYY-MM-DD.");
                }
            }

            String costtype = "";
            System.out.println("\nCategory:");
            showChoices(conn, "costtypeexplanation", "costtype");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-5): ");
                String in = sc.nextLine().trim();
                if (in.matches("[1-5]")) {
                    costtype = exp_categories[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter a number from 1 to 5.");
                }
            }

            String desc = "";
            valid = false;
            while (!valid) {
                System.out.print("Description (max 255): ");
                desc = sc.nextLine().trim();
                if (desc.isEmpty() || desc.length() > 255) {
                    System.out.println("Description is required (max of 255 characters).");
                } else {
                    valid = true;
                }
            }

            String doctype = "";
            System.out.println("\nDocument type:  [1] Receipt [2] Certification");
            valid = false;
            while (!valid) {
                System.out.print("Choose (1-2): ");
                String in = sc.nextLine().trim();
                if (in.matches("[1-2]")) {
                    doctype = doc_types[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1 or 2 only.");
                }
            }

            String docref = "";
            valid = false;
            while (!valid) {
                System.out.print("Document reference (max 40): ");
                docref = sc.nextLine().trim();
                if (docref.isEmpty() || docref.length() > 40) {
                    System.out.println("This is required (max of 40 characters).");
                } else {
                    valid = true;
                }
            }

            BigDecimal amount = null;
            valid = false;
            while (!valid) {
                System.out.print("Approved amount (PHP): ");
                try {
                    amount = new BigDecimal(sc.nextLine().trim());
                    if (amount.signum() <= 0 || amount.scale() > 2) {
                        System.out.println("Amount must be a positive decimal with a max of 2 decimal places.");
                    } else {
                        valid = true;
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Error: enter a valid number");
                }
            }

            String remarks = "";
            valid = false;
            while (!valid) {
                System.out.print("Remarks (optional): ");
                remarks = sc.nextLine().trim();
                if (remarks.length() > 255) {
                    System.out.println("You exceeted a max of 255 characters.");
                } else {
                    valid = true;
                }
            }

            conn.setAutoCommit(false);
            try {
                getOneValue(conn, "SELECT awardno FROM award WHERE awardno = ? FOR UPDATE", awardno);

                award = loadAward(conn, awardno);
                String error = null;
                if (!award.status.equals("Active")) {
                    error = "The award is no longer active.";
                } else {
                    error = checkExpense(conn, award, date, costtype, desc, doctype, amount, "");
                }

                if (error != null) {
                    conn.rollback();
                    System.out.println(error);
                    return;
                }

                PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO studycost (costno, awardno, costdate, costtype, costdesc, doctype,
                        docref, amount, remarks, revno) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1)""");
                ps.setString(1, costno);
                ps.setString(2, awardno);
                ps.setDate(3, java.sql.Date.valueOf(date));
                ps.setString(4, costtype);
                ps.setString(5, desc);
                ps.setString(6, doctype);
                ps.setString(7, docref);
                ps.setBigDecimal(8, amount);
                if (remarks.isEmpty()) {
                    ps.setNull(9, java.sql.Types.VARCHAR);
                } else {
                    ps.setString(9, remarks);
                }
                ps.executeUpdate();
                ps.close();

                conn.commit();
                System.out.println(">> Expense " + costno + " has been recorded.");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: nothing was saved: " + e.getMessage());
            }
        } finally {
            conn.close();
        }
    }


    private static void searchExpenses(Scanner sc) throws SQLException {
        System.out.println("\n-- Search Study Expenses (press the enter key to skip) --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            System.out.print("Cost reference contains: ");
            String costno = sc.nextLine().trim();
            System.out.print("Award reference contains: ");
            String awardno = sc.nextLine().trim();
            System.out.print("Student number contains: ");
            String studno = sc.nextLine().trim();
            System.out.print("Document reference contains: ");
            String docref = sc.nextLine().trim();

            String type = "";
            System.out.println("\nCategory:");
            showChoices(conn, "costtypeexplanation", "costtype");
            valid = false;
            while (!valid) {
                System.out.print("Choose from 1-5 or enter key for all: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-5]")) {
                    type = exp_categories[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1 to 5 or press the enter key.");
                }
            }

            LocalDate from = null;
            LocalDate to = null;
            valid = false;
            while (!valid) {
                System.out.print("\nExpense date from (YYYY-MM-DD)(Enter key to leave blank): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else {
                    try {
                        from = LocalDate.parse(in);
                        valid = true;
                    } catch (Exception e) {
                        System.out.println("Date should be in the format YYYY-MM-DD.");
                    }
                }
            }
            valid = false;
            while (!valid) {
                System.out.print("Expense date to (YYYY-MM-DD)(Enter key to leave blank): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else {
                    try {
                        to = LocalDate.parse(in);
                        valid = true;
                    } catch (Exception e) {
                        System.out.println("Date should be in the format YYYY-MM-DD.");
                    }
                }
            }
            if (from != null && to != null && from.isAfter(to)) {
                System.out.println("The start date cant be after the end date.");
                return;
            }

            String sql = """
                    SELECT sc.costno, sc.awardno, a.studno, s.fullname, sc.costdate, sc.costtype,
                    sc.costdesc, sc.doctype, sc.docref, sc.amount
                    FROM studycost sc JOIN award a ON a.awardno = sc.awardno
                    JOIN scholar s ON s.studno = a.studno WHERE 1 = 1""";
            ArrayList<Object> params = new ArrayList<>();

            if (!costno.isEmpty()) {
                sql += " AND sc.costno LIKE ?";
                params.add("%" + costno + "%");
            }
            if (!awardno.isEmpty()) {
                sql += " AND sc.awardno LIKE ?";
                params.add("%" + awardno + "%");
            }
            if (!studno.isEmpty()) {
                sql += " AND a.studno LIKE ?";
                params.add("%" + studno + "%");
            }
            if (!type.isEmpty()) {
                sql += " AND sc.costtype = ?";
                params.add(type);
            }
            if (!docref.isEmpty()) {
                sql += " AND sc.docref LIKE ?";
                params.add("%" + docref + "%");
            }
            if (from != null) {
                sql += " AND sc.costdate >= ?";
                params.add(java.sql.Date.valueOf(from));
            }
            if (to != null) {
                sql += " AND sc.costdate <= ?";
                params.add(java.sql.Date.valueOf(to));
            }
            sql += " ORDER BY sc.costdate DESC, sc.costno";

            PreparedStatement ps = conn.prepareStatement(sql);
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            ResultSet rs = ps.executeQuery();

            int count = 0;
            System.out.println();
            while (rs.next()) {
                count++;
                System.out.println(rs.getString("costno") + " | award " + rs.getString("awardno")
                        + " | " + rs.getString("studno") + " " + rs.getString("fullname")
                        + " | " + rs.getDate("costdate") + " | " + rs.getString("costtype")
                        + " | " + rs.getString("costdesc")
                        + " | " + rs.getString("doctype") + " " + rs.getString("docref")
                        + " | PHP " + rs.getBigDecimal("amount"));
            }
            rs.close();
            ps.close();

            if (count == 0) {
                System.out.println("No approved expenses match those fields ");
            } else {
                System.out.print("Enter a cost reference to view details (enter key to go back): ");
                String selected = sc.nextLine().trim();
                if (!selected.isEmpty()) {
                    showExpense(conn, selected);
                }
            }
        } finally {
            conn.close();
        }
    }


    private static void showExpense(Connection conn, String costno) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("SELECT * FROM studycost WHERE costno = ?");
        ps.setString(1, costno);
        ResultSet rs = ps.executeQuery();

        if (!rs.next()) {
            System.out.println("No expense with reference " + costno + ".");
        } else {
            System.out.println("\n== Expense " + costno + " ==");
            System.out.println("Award      : " + rs.getString("awardno"));
            System.out.println("Date       : " + rs.getDate("costdate"));
            System.out.println("Category   : " + rs.getString("costtype"));
            System.out.println("Description: " + rs.getString("costdesc"));
            System.out.println("Document   : " + rs.getString("doctype") + " " + rs.getString("docref"));
            System.out.println("Amount     : PHP " + rs.getBigDecimal("amount"));
            System.out.println("Remarks    : " + rs.getString("remarks"));
            System.out.println("Revision   : " + rs.getInt("revno"));

            AwardInfo award = loadAward(conn, rs.getString("awardno"));
            if (award != null) {
                printAwardInfo(conn, award);
            }
        }
        rs.close();
        ps.close();
    }


    private static void updateExpense(Scanner sc) throws SQLException {
        System.out.println("\n-- Update Study Expense --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            System.out.print("Cost reference to update: ");
            String costno = sc.nextLine().trim();

            PreparedStatement ps = conn.prepareStatement("SELECT * FROM studycost WHERE costno = ?");
            ps.setString(1, costno);
            ResultSet rs = ps.executeQuery();

            if (!rs.next()) {
                System.out.println("No expense with the reference " + costno + ".");
                rs.close();
                ps.close();
                return;
            }

            String awardno = rs.getString("awardno");
            LocalDate date = rs.getDate("costdate").toLocalDate();
            String costtype = rs.getString("costtype");
            String desc = rs.getString("costdesc");
            String doctype = rs.getString("doctype");
            String docref = rs.getString("docref");
            BigDecimal amount = rs.getBigDecimal("amount");
            String remarks = rs.getString("remarks");
            int revno = rs.getInt("revno");
            rs.close();
            ps.close();

            showExpense(conn, costno);
            System.out.println("\nThe cost reference and award cannot be changed.");
            System.out.println("Press the enter key on any question to keep the current value.");

            valid = false;
            while (!valid) {
                System.out.print("\nExpense date [" + date + "]: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else {
                    try {
                        date = LocalDate.parse(in);
                        valid = true;
                    } catch (Exception e) {
                        System.out.println("Use the format YYYY-MM-DD.");
                    }
                }
            }

            System.out.println("\nCategory (current: " + costtype + "):");
            showChoices(conn, "costtypeexplanation", "costtype");
            valid = false;
            while (!valid) {
                System.out.print("Choose a number from 1 to 5 and enter key to keep: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-5]")) {
                    costtype = exp_categories[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1 to 5 or press enter key.");
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("\nDescription [" + desc + "]: ");
                String in = sc.nextLine().trim();
                if (in.length() > 255) {
                    System.out.println("Error: max of 255 characters.");
                } else {
                    if (!in.isEmpty()) {
                        desc = in;
                    }
                    valid = true;
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("Document type, 1 = Receipt, 2 = Certification [" + doctype + "]: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-2]")) {
                    doctype = doc_types[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter either 1 and 2 or press enter key.");
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("Document reference [" + docref + "]: ");
                String in = sc.nextLine().trim();
                if (in.length() > 40) {
                    System.out.println("Error: max of 40 characters only.");
                } else {
                    if (!in.isEmpty()) {
                        docref = in;
                    }
                    valid = true;
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("Amount [" + amount + "]: ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else {
                    try {
                        BigDecimal value = new BigDecimal(in);
                        if (value.signum() <= 0 || value.scale() > 2) {
                            System.out.println("Amount should be a positive number with max of 2 decimal places.");
                        } else {
                            amount = value;
                            valid = true;
                        }
                    } catch (NumberFormatException e) {
                        System.out.println("Error: enter a valid number.");
                    }
                }
            }

            valid = false;
            while (!valid) {
                System.out.print("Remarks [" + remarks + "]: ");
                String in = sc.nextLine().trim();
                if (in.length() > 255) {
                    System.out.println("Error: max of 255 characters.");
                } else {
                    if (!in.isEmpty()) {
                        remarks = in;
                    }
                    valid = true;
                }
            }

            conn.setAutoCommit(false);
            try {
                getOneValue(conn, "SELECT awardno FROM award WHERE awardno = ? FOR UPDATE", awardno);
                AwardInfo award = loadAward(conn, awardno);
                String error = checkExpense(conn, award, date, costtype, desc, doctype, amount, costno);

                if (error != null) {
                    conn.rollback();
                    System.out.println(error);
                    return;
                }

                PreparedStatement p1 = conn.prepareStatement("""
                        UPDATE studycost SET costdate = ?, costtype = ?, costdesc = ?, doctype = ?,
                        docref = ?, amount = ?, remarks = ?, revno = revno + 1
                        WHERE costno = ? AND revno = ?""");
                p1.setDate(1, java.sql.Date.valueOf(date));
                p1.setString(2, costtype);
                p1.setString(3, desc);
                p1.setString(4, doctype);
                p1.setString(5, docref);
                p1.setBigDecimal(6, amount);
                p1.setString(7, remarks);
                p1.setString(8, costno);
                p1.setInt(9, revno);
                int rowsChanged = p1.executeUpdate();
                p1.close();

                if (rowsChanged == 0) {
                    conn.rollback();
                    System.out.println("There is a newer version of this expense. "
                            + "Reload and try again.");
                    return;
                }

                conn.commit();
                System.out.println("Expense has been updated (revision is now " + (revno + 1) + ").");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: nothing was saved: " + e.getMessage());
            }
        } finally {
            conn.close();
        }
    }


    private static void deleteExpense(Scanner sc) throws SQLException {
        System.out.println("\n-- Delete Erroneous Study Expense --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            System.out.print("Cost reference to delete: ");
            String costno = sc.nextLine().trim();
            String awardno = getOneValue(conn, "SELECT awardno FROM studycost WHERE costno = ?", costno);

            if (awardno == null) {
                System.out.println("No expense with reference " + costno + ".");
                return;
            }

            showExpense(conn, costno);

            System.out.print("Delete expense " + costno + "? (confirm by typing YES): ");
            String answer = sc.nextLine().trim();
            if (!answer.equals("YES")) {
                System.out.println("Deletion cancelled.");
                return;
            }

            conn.setAutoCommit(false);
            try {
                getOneValue(conn, "SELECT awardno FROM award WHERE awardno = ? FOR UPDATE", awardno);

                BigDecimal remaining = totalCosts(conn, awardno, costno);
                BigDecimal released = totalReleased(conn, awardno);

                if (remaining.compareTo(released) < 0) {
                    conn.rollback();
                    System.out.println("Error: the remaining approved expenses (PHP " + remaining
                            + ") isnt enough to cover the PHP " + released + " already released.");
                    return;
                }

                PreparedStatement ps = conn.prepareStatement("DELETE FROM studycost WHERE costno = ?");
                ps.setString(1, costno);
                ps.executeUpdate();
                ps.close();

                conn.commit();
                System.out.println(">> Expense " + costno + " deleted.");
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Error: nothing was deleted: " + e.getMessage());
            }
        } finally {
            conn.close();
        }
    }


    private static void scholarshipAwardApprovals(Scanner sc) throws SQLException {
        System.out.println("\n-- Report 2: Scholarship Award Approvals --");
        Connection conn = DatabaseConnection.getConnection();

        try {
            boolean valid;

            LocalDate start = null;
            LocalDate end = null;
            valid = false;
            while (!valid) {
                try {
                    System.out.print("Start date (YYYY-MM-DD): ");
                    start = LocalDate.parse(sc.nextLine().trim());
                    System.out.print("End date   (YYYY-MM-DD): ");
                    end = LocalDate.parse(sc.nextLine().trim());
                    if (start.isAfter(end)) {
                        System.out.println("The start date cant be after the end date.");
                    } else {
                        valid = true;
                    }
                } catch (Exception e) {
                    System.out.println("Wrong date format (YYYY-MM-DD).");
                }
            }

            System.out.print("Program code (enter key for all): ");
            String code = sc.nextLine().trim();

            String type = "";
            System.out.println("\nSupport model: [1] FixedAllowance [2] ExpenseSupport");
            valid = false;
            while (!valid) {
                System.out.print("Choose either 1-2, or enter for all): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    valid = true;
                } else if (in.matches("[1-2]")) {
                    type = funding_type[Integer.parseInt(in) - 1];
                    valid = true;
                } else {
                    System.out.println("Enter 1 or 2 or press enter.");
                }
            }

            int minAwards = 0;
            valid = false;
            while (!valid) {
                System.out.print("Minimum award count (enter key for 0): ");
                String in = sc.nextLine().trim();
                if (in.isEmpty()) {
                    minAwards = 0;
                    valid = true;
                } else if (in.matches("[0-9]{1,9}")) {
                    minAwards = Integer.parseInt(in);
                    valid = true;
                } else {
                    System.out.println("Enter a whole number that is 0 or higher.");
                }
            }

            String sql = """
                    SELECT p.progcode, p.progname, p.progtype,
                    COUNT(a.awardno) AS awardcount,
                    COUNT(DISTINCT a.studno) AS scholarcount,
                    MIN(a.awarddt) AS firstdate, MAX(a.awarddt) AS lastdate
                    FROM program p LEFT JOIN award a
                    ON a.progcode = p.progcode AND a.awarddt BETWEEN ? AND ?
                    WHERE 1 = 1\s""";
            ArrayList<Object> params = new ArrayList<>();
            params.add(java.sql.Date.valueOf(start));
            params.add(java.sql.Date.valueOf(end));

            if (!code.isEmpty()) {
                sql += " AND p.progcode = ?";
                params.add(code);
            }
            if (!type.isEmpty()) {
                sql += " AND p.progtype = ?";
                params.add(type);
            }
            sql += """
                    GROUP BY p.progcode, p.progname, p.progtype
                    HAVING COUNT(a.awardno) >= ?
                    ORDER BY awardcount DESC, p.progcode""";
            params.add(minAwards);

            System.out.println("\n==========================================================================================");
            System.out.println("REPORT 2: SCHOLARSHIP AWARD APPROVALS");
            System.out.println("Responsible Member : Harby Kent Y. Chong (Program & Study Expense Management)");
            System.out.println("Reporting Period   : " + start + " to " + end + " (Inclusive | Date Basis: Award Approval Date)");
            System.out.printf("Filters            : Program=%s | Model=%s | Min Award Count=%d%n",
                    code.isEmpty() ? "ALL" : code,
                    type.isEmpty() ? "ALL" : type,
                    minAwards);
            System.out.println("==========================================================================================");

            PreparedStatement ps = conn.prepareStatement(sql);
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            ResultSet rs = ps.executeQuery();

            int rows = 0;
            while (rs.next()) {
                rows++;
                String first = "";
                String last = "";
                if (rs.getDate("firstdate") != null) {
                    first = rs.getDate("firstdate").toString();
                    last = rs.getDate("lastdate").toString();
                }
                System.out.println(rs.getString("progcode") + " | " + rs.getString("progname")
                        + " | " + rs.getString("progtype")
                        + " | awards: " + rs.getInt("awardcount")
                        + " | scholars: " + rs.getInt("scholarcount")
                        + " | earliest: " + first + " | latest: " + last);
            }
            rs.close();
            ps.close();

            if (rows == 0) {
                System.out.println("No programs match the fields.");
            }
        } finally {
            conn.close();
        }
    }


    private static void showChoices(Connection conn, String table, String column) throws SQLException {
        Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("""
                SELECT %s, description FROM %s ORDER BY %s""".formatted(column, table, column));
        int number = 1;
        while (rs.next()) {
            System.out.println("  [" + number + "] " + rs.getString(1) + " - " + rs.getString(2));
            number++;
        }
        rs.close();
        st.close();
    }


    private static String getOneValue(Connection conn, String sql, String param) throws SQLException {
        PreparedStatement ps = conn.prepareStatement(sql);
        ps.setString(1, param);
        ResultSet rs = ps.executeQuery();
        String value = null;
        if (rs.next()) {
            value = rs.getString(1);
        }
        rs.close();
        ps.close();
        return value;
    }


    private static boolean rowExists(Connection conn, String sql, String param) throws SQLException {
        return getOneValue(conn, sql, param) != null;
    }


    private static BigDecimal totalCosts(Connection conn, String awardno, String skipCostno) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("""
                SELECT COALESCE(SUM(amount), 0) FROM studycost WHERE awardno = ? AND costno <> ?""");
        ps.setString(1, awardno);
        ps.setString(2, skipCostno);
        ResultSet rs = ps.executeQuery();
        rs.next();
        BigDecimal total = rs.getBigDecimal(1);
        rs.close();
        ps.close();
        return total;
    }


    private static BigDecimal totalReleased(Connection conn, String awardno) throws SQLException {
        PreparedStatement ps = conn.prepareStatement("""
                SELECT COALESCE(SUM(amount), 0) FROM disburse WHERE awardno = ?""");
        ps.setString(1, awardno);
        ResultSet rs = ps.executeQuery();
        rs.next();
        BigDecimal total = rs.getBigDecimal(1);
        rs.close();
        ps.close();
        return total;
    }

}