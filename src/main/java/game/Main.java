package game;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import bots.BotRegistry;
import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;

public class Main {

    private static final int[] ANTE_LEVELS = {1, 2, 3, 5, 10, 20};

    public static void main(String[] args) {

        Scanner in = new Scanner (System.in);

        int numPlayers = askPlayers(in);
        // CHANGED (GUI merge): same choices as the GUI's deck setup menu: 3 to 5 ranks (J Q K, + A, + 10)
        // and 2 or 3 suits (Diamonds + Spades, + Clubs), instead of "extra rank / extra suit" yes/no
        int numRanks = askIntBetween(in, "How many ranks? 3 = J Q K, 4 = + A, 5 = + 10: ", 3, 5);
        int numSuits = askIntBetween(in, "How many suits? 2 = Diamonds + Spades, 3 = + Clubs: ", 2, 3);
        int increaseEvery = askPositiveInt(in, "Increase the ante every how many hands? (1 or more): ");

        String[] names = {"Alice", "Bob", "Charlie", "Diana"}; // CHANGED (GUI merge): 4th player
        List<Player> players = new ArrayList<>();
        PlayerAgent[] agents = new PlayerAgent[numPlayers];
        for (int i=0; i < numPlayers; i++) {
            players.add(new Player(names[i], 20));
            // CHANGED (phase 2): choose who plays each seat (was always new RandomAgent())
            agents[i] = askAgent(in, "Who plays " + names[i] + "?");
        }

        GameState state = new GameState(players, numRanks, numSuits);
        Rules rules = new LeducRules();

        AnteSchedule anteSchedule = new AnteSchedule(ANTE_LEVELS, increaseEvery);
        GameFlow flow = new GameFlow(state, rules, agents, anteSchedule);
        flow.playHands(10);

        System.out.println("Final chips:");
        for (Player p : players) {
            System.out.println("  " + p.getName() + ": " + p.getChips());
        }
    }

    // FIX (branch alex): this method was lost in the merge 2871e89 (Alysha -> Bekir), but main() still calls it,
    // so the project did not compile. Restored from Maria's commit 749bff0.
    private static PlayerAgent askAgent(Scanner in, String playerName) {
        while (true) {
            System.out.print("Who controls " + playerName + "? (human, greedy or random): ");
            String s = in.nextLine().trim().toLowerCase();
            if (s.equals("human") || s.equals("h")) return new HumanAgent(in);
            if (s.equals("greedy") || s.equals("g")) return new GreedyAgent();
            if (s.equals("random") || s.equals("r")) return new RandomAgent();
            System.out.println("Please answer human, greedy or random");
        }
    }

    // CHANGED (GUI merge): no longer used (ranks/suits are now asked with askIntBetween), kept for later
    private static boolean yesOrNo(Scanner in, String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = in.nextLine().trim().toLowerCase();
            if (s.equals("yes") || s.equals ("y")) return true;
            if (s.equals("no") || s.equals("n")) return false;
            System.out.println("Please answer yes or no");
        }
    }

    private static int askPositiveInt(Scanner in, String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = in.nextLine().trim();
            try {
                int value = Integer.parseInt(s);
                if (value >= 1) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // the user typed something that is not a number (like "abc"), ask again below
            }
            System.out.println("Please enter a whole number of 1 or more");
        }
    }

    // CHANGED (GUI merge): 2 to 4 players (was 2 or 3), like the GUI
    private static int askPlayers(Scanner in) {
        return askIntBetween(in, "Enter the number of players (2 to 4): ", 2, 4);
    }

    // CHANGED (GUI merge): added, used for the number of players, ranks and suits
    private static int askIntBetween(Scanner in, String prompt, int min, int max) {
        while (true) {
            System.out.print(prompt);
            String s = in.nextLine().trim();
            try {
                int value = Integer.parseInt(s);
                if (value >= min && value <= max) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // not a number, ask again below
            }
            System.out.println("Please enter a number from " + min + " to " + max);
        }
    }
}
