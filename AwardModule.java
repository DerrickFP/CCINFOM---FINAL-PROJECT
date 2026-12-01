import java.util.Scanner;

public class AwardModule {
    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 3: AWARD MANAGEMENT ---");
            System.out.println("  [1] Grant New Award (Create)");
            System.out.println("  [2] Search / View Awards (Read)");
            System.out.println("  [3] Update Award Coverage / Ceiling (Update)");
            System.out.println("  [4] Complete or Cancel Award (Status Change)");
            System.out.println("  [5] Delete Erroneous Award (Delete)");
            System.out.println("  [6] Report 3: Approved Awards by Program and Status");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-6): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    System.out.println(">> [TODO] Create Award");
                    break;
                case "2":
                    System.out.println(">> [TODO] Read / Search Awards");
                    break;
                case "3":
                    System.out.println(">> [TODO] Update Award (with REVNO check)");
                    break;
                case "4":
                    System.out.println(">> [TODO] Complete or Cancel Award");
                    break;
                case "5":
                    System.out.println(">> [TODO] Delete Award (only if no expenses/releases exist)");
                    break;
                case "6":
                    System.out.println(">> [TODO] Generate Report 3: Approved Awards by Program and Status");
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