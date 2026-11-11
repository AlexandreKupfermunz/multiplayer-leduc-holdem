package bots;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import game.AnteSchedule;
import game.GameFlow;
import game.GreedyAgent;
import game.LeducRules;
import game.PlayerAgent;
import game.RandomAgent;
import objects.GameState;
import objects.Player;

/**
 * Trains the Q-table of QLearningAgent by playing many games with the team's engine
 * (GameState + LeducRules + GameFlow), without the GUI.
 *
 * Every training game picks a random setup (2-4 players, 3-5 ranks, 2-3 suits, 20/50/100 chips)
 * and random opponents: another Q-learning bot sharing the same table (self-play), humanlike,
 * greedy or random. Mixing opponents keeps the bot from learning tricks that only work against one.
 *
 * Exploration (random moves) starts at 30% and goes down to 5% during training.
 * Training runs once, the first time a QLearningAgent is created, and the table is kept for the rest
 * of the program. A fixed seed gives the same table every time.
 */
public final class QLearningTrainer {

    private static final int TRAINING_HANDS = 300_000;
    private static final long SEED = 2026;
    private static final double EPSILON_START = 0.3;
    private static final double EPSILON_END = 0.05;
    private static final double ALPHA_MIN = 0.001;
    private static final int MAX_HANDS_PER_GAME = 200;

    private static QLearningAgent.Table trained;

    private QLearningTrainer() {
    }

    public static synchronized QLearningAgent.Table trainedTable() {
        if (trained == null) trained = train();
        return trained;
    }

    private static QLearningAgent.Table train() {
        QLearningAgent.Table table = new QLearningAgent.Table();
        Random rng = new Random(SEED);
        PrintStream out = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream())); // GameFlow prints every move
        try {
            int played = 0;
            while (played < TRAINING_HANDS) {
                double epsilon = EPSILON_START + (EPSILON_END - EPSILON_START) * played / TRAINING_HANDS;
                played += playGame(table, epsilon, rng);
            }
        } finally {
            System.setOut(out);
        }
        return table;
    }

    // One training game. Returns the number of hands played
    private static int playGame(QLearningAgent.Table table, double epsilon, Random rng) {
        int numPlayers = 2 + rng.nextInt(3);
        int ranks = 3 + rng.nextInt(3);
        int suits = 2 + rng.nextInt(2);
        int chips = new int[] {20, 50, 100}[rng.nextInt(3)];

        PlayerAgent[] seats = new PlayerAgent[numPlayers];
        seats[0] = new QLearningAgent(table, epsilon, ALPHA_MIN, new Random(rng.nextLong()));
        for (int i = 1; i < numPlayers; i++) {
            switch (rng.nextInt(4)) {
                case 0 -> seats[i] = new QLearningAgent(table, epsilon, ALPHA_MIN, new Random(rng.nextLong()));
                case 1 -> seats[i] = new HumanLikeAgent();
                case 2 -> seats[i] = new GreedyAgent();
                default -> seats[i] = new RandomAgent();
            }
        }

        List<Player> players = new ArrayList<>();
        for (int i = 0; i < numPlayers; i++) players.add(new Player("P" + (i + 1), chips));
        GameState state = new GameState(players, ranks, suits, new Random(rng.nextLong()));
        GameFlow flow = new GameFlow(state, new LeducRules(), seats, AnteSchedule.constant(1));

        int hands = 0;
        while (hands < MAX_HANDS_PER_GAME && playersWithChips(players) >= 2) {
            flow.playHand();
            hands++;
        }
        return hands;
    }

    private static int playersWithChips(List<Player> players) {
        int n = 0;
        for (Player p : players) if (p.getChips() >= 1) n++;
        return n;
    }
}
