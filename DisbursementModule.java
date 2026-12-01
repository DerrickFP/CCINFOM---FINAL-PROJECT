import java.util.Scanner;

public class DisbursementModule {
    public static void openMenu(Scanner scanner) {
        boolean inModule = true;

        while (inModule) {
            System.out.println("\n--- MODULE 4: DISBURSEMENT MANAGEMENT ---");
            System.out.println("  [1] Record New Release / Disbursement (Create)");
            System.out.println("  [2] Search / View Releases (Read)");
            System.out.println("  [3] Update Release Details (Update)");
            System.out.println("  [4] Delete Erroneous Release (Delete)");
            System.out.println("  [5] Report 4: Disbursement Releases by Program");
            System.out.println("  [0] Return to Main Menu");
            System.out.print("Select an option (0-5): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    System.out.println(">> [TODO] Record Disbursement (auto-increment PAYSEQ per AWARDNO)");
                    break;
                case "2":
                    System.out.println(">> [TODO] Read / Search Disbursements");
                    break;
                case "3":
                    System.out.println(">> [TODO] Update Disbursement (with REVNO check)");
                    break;
                case "4":
                    System.out.println(">> [TODO] Delete Erroneous Disbursement");
                    break;
                case "5":
                    System.out.println(">> [TODO] Generate Report 4: Disbursement Releases by Program");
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