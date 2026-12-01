import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        boolean running = true;

        while (running) {
            System.out.println("\n=======================================================");
            System.out.println("  G06 SCHOLARSHIP DISBURSEMENT MANAGEMENT SYSTEM");
            System.out.println("=======================================================");
            System.out.println("  [1] Module 1: Scholar Registration Management");
            System.out.println("  [2] Module 2: Program & Study Expense Management");
            System.out.println("  [3] Module 3: Award Management");
            System.out.println("  [4] Module 4: Disbursement Management");
            System.out.println("  [0] Exit System");
            System.out.println("=======================================================");
            System.out.print("Select a module (0-4): ");

            String input = scanner.nextLine().trim();

            switch (input) {
                case "1":
                    ScholarModule.openMenu(scanner);
                    break;
                case "2":
                    ProgramExpenseModule.openMenu(scanner);
                    break;
                case "3":
                    AwardModule.openMenu(scanner);
                    break;
                case "4":
                    DisbursementModule.openMenu(scanner);
                    break;
                case "0":
                    System.out.println("Exiting system. Goodbye!");
                    running = false;
                    break;
                default:
                    System.out.println("[!] Invalid choice. Please enter a number from 0 to 4.");
            }
        }

        scanner.close();


    }
}