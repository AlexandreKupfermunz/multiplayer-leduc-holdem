package bots;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import game.HandObserver;
import game.PlayerAgent;
import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;
import objects.Rank;

/**
 * Q-learning bot
 *
 * The bot keeps a table: for every situation (state) and every action it stores Q = how many antes it
 * expects to win by the end of the hand if it plays that action there. It plays the action with the
 * highest Q, and after every hand it corrects the Q values of the moves it made with:
 *
 *     Q(s, a) <- Q(s, a) + alpha * (target - Q(s, a))
 *
 *     target = max Q(s', a')   if the bot has to decide again later in the same hand (s' = that next state)
 *     target = reward          after its last decision: chips won or lost in the hand / ante
 *
 * Before its first game the table is filled by QLearningTrainer (training games against other bots).
 * During real games it keeps learning, so it adapts to the opponent it plays against.
 */
public class QLearningAgent implements PlayerAgent, HandObserver {

    //TABLE

    /** The Q-table: state -> {Q of FOLD, CHECK, CALL, RAISE} and how often each value was updated. */
    public static class Table {
        private final Map<Integer, double[]> q = new HashMap<>();
        private final Map<Integer, int[]> visits = new HashMap<>();

        double get(int state, Action a) {
            double[] values = q.get(state);
            return values == null ? 0.0 : values[a.ordinal()]; // never seen: 0
        }

        double max(int state, List<Action> actions) {
            double best = Double.NEGATIVE_INFINITY;
            for (Action a : actions) best = Math.max(best, get(state, a));
            return best;
        }

        /** The learning rate is 1 / (number of updates): Q becomes the average of the results seen,
         *  but never below alphaMin, so the bot can still change its mind later. */
        void update(int state, Action a, double target, double alphaMin) {
            double[] values = q.computeIfAbsent(state, k -> new double[Action.values().length]);
            int[] counts = visits.computeIfAbsent(state, k -> new int[Action.values().length]);
            int i = a.ordinal();
            counts[i]++;
            double alpha = Math.max(alphaMin, 1.0 / counts[i]);
            values[i] += alpha * (target - values[i]);
        }

        Table copy() {
            Table c = new Table();
            q.forEach((s, v) -> c.q.put(s, v.clone()));
            visits.forEach((s, v) -> c.visits.put(s, v.clone()));
            return c;
        }

        int size() {
            return q.size();
        }
    }

    //BOT

    private static final double ALPHA_MIN_PLAYING = 0.02;

    private final Table table;
    private final double epsilon;   // chance of a random move (exploration), 0 in real games
    private final double alphaMin;
    private final Random rng;

    // the bot's previous decision in the current hand, to update it once we know what came after
    private int previousState = -1;
    private Action previousAction;
    private int chipsAtStart = -1;  // chips before this hand's ante
    private int ante = 1;

    /** Used by BotRegistry: a copy of the trained table, no random moves, keeps learning. */
    public QLearningAgent() {
        this(QLearningTrainer.trainedTable().copy(), 0.0, ALPHA_MIN_PLAYING, new Random());
    }

    QLearningAgent(Table table, double epsilon, double alphaMin, Random rng) {
        this.table = table;
        this.epsilon = epsilon;
        this.alphaMin = alphaMin;
        this.rng = rng;
    }

    @Override
    public Action chooseAction(GameState view, List<Action> legalActions) {
        List<Action> actions = new java.util.ArrayList<>(legalActions);
        if (actions.contains(Action.CHECK)) actions.remove(Action.FOLD); // folding when checking is free is never better
        if (actions.size() == 1) return actions.get(0);                 // nothing to decide (e.g. all-in)

        Player me = view.getCurrentPlayer();
        if (chipsAtStart < 0) { // first decision of the hand
            chipsAtStart = me.getChips() + me.getCurrentBet();
            ante = view.getAnte();
        }
        int state = encodeState(view);

        // learn: the previous decision of this hand led here, so its target is the best Q from here
        if (previousState >= 0) {
            table.update(previousState, previousAction, table.max(state, actions), alphaMin);
        }

        // choose: usually the best action, sometimes (epsilon) a random one to try new things
        Action chosen = rng.nextDouble() < epsilon ? actions.get(rng.nextInt(actions.size())) : best(state, actions);

        previousState = state;
        previousAction = chosen;
        return chosen;
    }

    /** End of the hand: the last decision learns the real result (chips won or lost, in antes) */
    @Override
    public void handFinished(GameState view, int mySeat) {
        if (previousState >= 0) {
            double reward = (view.getPlayers().get(mySeat).getChips() - chipsAtStart) / (double) ante;
            table.update(previousState, previousAction, reward, alphaMin);
        }
        previousState = -1;
        chipsAtStart = -1;
    }

    /** Action with the highest Q; ties are broken at random */
    private Action best(int state, List<Action> actions) {
        Action best = null;
        double bestQ = Double.NEGATIVE_INFINITY;
        int ties = 0;
        for (Action a : actions) {
            double q = table.get(state, a);
            if (q > bestQ) { bestQ = q; best = a; ties = 1; }
            else if (q == bestQ && rng.nextInt(++ties) == 0) best = a;
        }
        return best;
    }

    //STATE

    /**
     * What the bot looks at, turned into one number. Relative features, so the same table works for
     * every deck size, number of players and ante of the menu:
     *   round       1 or 2
     *   strength    round 1: how many ranks of the deck beat my card (0..3)
     *               round 2: 0 = I paired the community card, else 1 + how many ranks beat my card (1..4)
     *   raises      raises so far in this betting round (0..2)
     *   facingBet   do I have to pay to stay in?
     *   opponents   opponents still in the hand (1..3)
     */
    static int encodeState(GameState view) {
        Player me = view.getCurrentPlayer();
        Card myCard = me.getHand().getCards().get(0);
        Card board = view.getCommunityCard();

        int highest = 0;
        int active = 0;
        for (Player p : view.getPlayers()) {
            if (p.isFolded()) continue;
            active++;
            highest = Math.max(highest, p.getCurrentBet());
        }

        int round = board == null ? 0 : 1;
        int strength = strength(myCard, board, view.getNumRanks());
        int raises = Math.min(2, view.getRaisesThisRound());
        int facingBet = highest > me.getCurrentBet() ? 1 : 0;
        int opponents = Math.min(3, Math.max(1, active - 1));

        return (((round * 5 + strength) * 3 + raises) * 2 + facingBet) * 3 + (opponents - 1);
    }

    private static int strength(Card myCard, Card board, int numRanks) {
        Rank[] ranks = Rank.values(); // the deck uses the first numRanks ranks
        int higher = 0;
        for (int i = 0; i < numRanks; i++) {
            boolean beatsMe = ranks[i].getValue() > myCard.getRank().getValue();
            if (beatsMe && (board == null || ranks[i] != board.getRank())) higher++;
        }
        if (board == null) return Math.min(3, higher);
        if (board.getRank() == myCard.getRank()) return 0; // pair
        return 1 + Math.min(3, higher);
    }
}
