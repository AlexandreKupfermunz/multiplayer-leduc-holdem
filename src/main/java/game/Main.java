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

    // CHANGED (phase 2): added. Asks who plays a seat: "human" (you type the moves) or the name of a bot
    // from bots.BotRegistry (random, humanlike, and every bot the team registers there).
    // Asks again until the answer is valid.
    private static PlayerAgent askAgent(Scanner in, String prompt) {
        while (true) {
            System.out.print(prompt + " (human, " + String.join(", ", BotRegistry.names()) + "): ");
            String name = in.nextLine().trim().toLowerCase();
            if (name.equals("human")) {
                return new ConsoleHuman(in);
            }
            try {
                return BotRegistry.create(name);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage()); // unknown name, ask again
            }
        }
    }

    // CHANGED (phase 2): added. A human player who types the moves in the console. Like a bot, it gets
    // the table as that player may see it (its own card only), see GameState.viewFor().
    private static class ConsoleHuman implements PlayerAgent {
        private final Scanner in;

        ConsoleHuman(Scanner in) {
            this.in = in;
        }

        @Override
        public Action chooseAction(GameState view, List<Action> legalActions) {
            Player me = view.getCurrentPlayer();
            Card myCard = me.getHand().getCards().get(0);
            Card board = view.getCommunityCard();
            int highest = 0;
            for (Player p : view.getPlayers()) {
                if (!p.isFolded()) highest = Math.max(highest, p.getCurrentBet());
            }

            System.out.println();
            System.out.println("--- " + me.getName() + ", your turn ---");
            System.out.println("Your card: " + myCard + "   Community card: " + (board == null ? "not shown yet" : board));
            System.out.println("Pot: " + view.getPotTotal() + "   Your chips: " + me.getChips()
                    + "   To call: " + (highest - me.getCurrentBet()));
            for (int i = 0; i < legalActions.size(); i++) {
                System.out.print((i + 1) + ") " + legalActions.get(i) + "   ");
            }
            System.out.println();

            while (true) {
                System.out.print("Your move (number or name): ");
                String s = in.nextLine().trim().toUpperCase();
                for (int i = 0; i < legalActions.size(); i++) {
                    if (s.equals(String.valueOf(i + 1)) || s.equals(legalActions.get(i).name())) {
                        return legalActions.get(i);
                    }
                }
                System.out.println("Please choose one of the moves above");
            }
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
