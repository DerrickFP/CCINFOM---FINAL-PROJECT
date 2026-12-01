import java.util.Scanner;

public class ProgramExpenseModule {
    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 2: PROGRAM & STUDY EXPENSE MANAGEMENT ---");
            System.out.println("  [1] Add New Program (Create)");
            System.out.println("  [2] Search / View Programs (Read)");
            System.out.println("  [3] Update Program / Agency Details (Update)");
            System.out.println("  [4] Delete Erroneous Program (Delete)");
            System.out.println("  [5] Manage Study Expenses (ExpenseSupport CRUD)");
            System.out.println("  [6] Report 2: Scholarship Award Approvals");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-6): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    System.out.println(">> [TODO] Create Program (FixedAllowance / ExpenseSupport)");
                    break;
                case "2":
                    System.out.println(">> [TODO] Read / Search Programs");
                    break;
                case "3":
                    System.out.println(">> [TODO] Update Program (with REVNO check)");
                    break;
                case "4":
                    System.out.println(">> [TODO] Delete Program (only if no awards exist)");
                    break;
                case "5":
                    System.out.println(">> [TODO] Study Expense Sub-Menu (STUDYCOST CRUD)");
                    break;
                case "6":
                    System.out.println(">> [TODO] Generate Report 2: Scholarship Award Approvals");
                    break;
                case "0":
                    inModule = false;
                    break;
                default:
                    System.out.println("[!] Invalid choice. Please enter a number from 0 to 6.");
            }
        }
    }
}