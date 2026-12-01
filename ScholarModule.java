import java.util.Scanner;

public class ScholarModule {
    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 1: SCHOLAR REGISTRATION MANAGEMENT ---");
            System.out.println("  [1] Add New Scholar (Create)");
            System.out.println("  [2] Search / View Scholars (Read)");
            System.out.println("  [3] Update Scholar Profile / College (Update)");
            System.out.println("  [4] Delete Erroneous Scholar (Delete)");
            System.out.println("  [5] Report 1: Scholar Award Participation");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-5): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    System.out.println(">> [TODO] Create Scholar");
                    break;
                case "2":
                    System.out.println(">> [TODO] Read / Search Scholars");
                    break;
                case "3":
                    System.out.println(">> [TODO] Update Scholar (with REVNO check)");
                    break;
                case "4":
                    System.out.println(">> [TODO] Delete Scholar (only if no awards exist)");
                    break;
                case "5":
                    System.out.println(">> [TODO] Generate Report 1: Scholar Award Participation");
                    break;
                case "0":
                    inModule = false;
                    break;
                default:
                    System.out.println("[!] Invalid choice. Please enter a number from 0 to 5.");
            }
        }
    }
}