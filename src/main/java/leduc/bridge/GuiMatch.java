package leduc.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import game.AnteSchedule;
import game.GameFlow;
import game.HandObserver;
import game.LeducRules;
import game.PlayerAgent;
import objects.Action;
import objects.Card;
import objects.Chips; // CHANGED (chips back in GUI)
import objects.GameState;
import objects.Player;
import objects.Rank;
import objects.Suit;

/**
 * One match played with the team's engine (GameState + LeducRules + GameFlow), driven by the GUI.
 *
 * GameFlow is a normal loop that asks each seat's PlayerAgent for a move. It runs on its own thread.
 * Every seat gets an agent from this class:
 *  - HumanSeat: sends the table to the GUI and waits until the player clicks a button
 *  - BotSeat:   sends the table to the GUI, waits for the GUI's "bot" command (so a bot move is
 *               visible for a moment), then lets the real bot (e.g. the team's RandomAgent) choose
 * Between hands the thread waits for "next". So every GUI command gets exactly one state back.
 */
class GuiMatch {
    /** The ante levels of the console version (game.Main). */
    static final int[] ANTE_LEVELS = {1, 2, 3, 5, 10, 20};

    private enum Waiting { NOTHING, HUMAN, BOT, NEXT_HAND, MATCH_OVER }

    private final String[] types;
    private final boolean[] isBot;
    private final GameState state;
    private final LeducRules rules = new LeducRules();
    private final GameFlow flow;
    private final AnteSchedule anteSchedule;
    private final List<Player> players = new ArrayList<>();

    private final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();   // GUI -> match thread
    private final BlockingQueue<String> outbox = new LinkedBlockingQueue<>();  // match thread -> GUI
    private final Thread thread;

    private volatile Waiting waiting = Waiting.NOTHING;
    private volatile List<Action> legal = List.of();
    private volatile String lastState;

    // only used on the match thread
    private int handsPlayed;
    private int[] chipsAtHandStart;
    private int[] won;
    private String event = "";
    private GameState.Round lastRound;

    /**
     * @param types      one player type per seat, e.g. {"human", "randombot"}
     * @param numRanks   3 = J,Q,K (standard), 4 = adds the Ace, 5 = adds the 10
     * @param numSuits   2 = Diamonds + Spades (standard), 3 = adds Clubs
     * @param anteEvery  raise the ante every N hands (ANTE_LEVELS), 0 = the ante stays 1
     */
    GuiMatch(String[] types, int numRanks, int numSuits, int anteEvery, int startingChips) {
        if (types.length < 2) throw new IllegalArgumentException("Need at least 2 players");
        if (numRanks < 3 || numRanks > Rank.values().length) throw new IllegalArgumentException("Ranks must be 3 to " + Rank.values().length);
        if (numSuits < 2 || numSuits > Suit.values().length) throw new IllegalArgumentException("Suits must be 2 to " + Suit.values().length);
        if (types.length + 1 > numRanks * numSuits)
            throw new IllegalArgumentException("Not enough cards for " + types.length + " players");
        if (startingChips < 1) throw new IllegalArgumentException("Starting chips must be at least 1");
        this.types = types;
        isBot = new boolean[types.length];
        PlayerAgent[] agents = new PlayerAgent[types.length];
        for (int i = 0; i < types.length; i++) {
            players.add(new Player("Player " + (i + 1), startingChips));
            PlayerAgent bot = EngineSession.createBot(types[i]);
            agents[i] = bot == null ? new HumanSeat(i) : new BotSeat(i, bot);
            isBot[i] = bot != null;
        }
        state = new GameState(players, numRanks, numSuits);
        anteSchedule = anteEvery <= 0 ? AnteSchedule.constant(1) : new AnteSchedule(ANTE_LEVELS, anteEvery);
        flow = new GameFlow(state, rules, agents, anteSchedule);
        thread = new Thread(this::run, "leduc-match");
        thread.setDaemon(true);
    }

    /** Starts dealing; returns the first state. */
    String start() {
        thread.start();
        return reply();
    }

    void stop() {
        thread.interrupt();
    }

    String lastState() {
        return lastState;
    }

    /** "act raise", "bot" or "next": checked here, then handed to the match thread. */
    String send(String command) {
        String[] parts = command.trim().split("\\s+");
        switch (parts[0]) {
            case "act" -> {
                if (waiting != Waiting.HUMAN) throw new IllegalStateException("It is not a human player's turn");
                if (parts.length < 2) throw new IllegalArgumentException("Usage: act <fold|check|call|raise>");
                Action a = Action.valueOf(parts[1].toUpperCase());
                if (!legal.contains(a)) throw new IllegalArgumentException(a + " is not allowed now");
            }
            case "bot" -> {
                if (waiting != Waiting.BOT) throw new IllegalStateException("It is not a bot's turn");
            }
            case "next" -> {
                if (waiting != Waiting.NEXT_HAND)
                    throw new IllegalStateException(waiting == Waiting.MATCH_OVER ? "The match is over" : "The hand is still running");
            }
            default -> throw new IllegalArgumentException("Unknown command: " + parts[0]);
        }
        inbox.add(command.trim());
        return reply();
    }

    private String reply() {
        try {
            String r = outbox.poll(30, TimeUnit.SECONDS);
            if (r == null) throw new IllegalStateException("The game engine did not answer");
            return r;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted");
        }
    }

    // ---------------------------------------------------------------- match thread

    private static class Stopped extends RuntimeException {
    }

    private void run() {
        try {
            while (true) {
                chipsAtHandStart = new int[players.size()];
                won = new int[players.size()];
                for (int i = 0; i < players.size(); i++) chipsAtHandStart[i] = players.get(i).getChips();
                event = "Hand " + (handsPlayed + 1) + " - ante " + anteSchedule.getAnte(handsPlayed + 1);
                lastRound = GameState.Round.PRETURN;

                flow.playHand(); // the team's game loop; asks HumanSeat/BotSeat for every move
                handsPlayed++;

                List<String> results = new ArrayList<>();
                for (int i = 0; i < players.size(); i++) {
                    Player p = players.get(i);
                    won[i] = p.getChips() - chipsAtHandStart[i] + p.getCurrentBet();
                    if (won[i] > 0) results.add(p.getName() + " wins " + won[i]);
                }
                event += (state.getRound() == GameState.Round.SHOWDOWN ? " - showdown: " : " - ") + String.join(", ", results);

                waiting = playersWhoCanPlayNextHand() < 2 ? Waiting.MATCH_OVER : Waiting.NEXT_HAND;
                publish();
                if (waiting == Waiting.MATCH_OVER) return;
                take(); // "next"
            }
        } catch (Stopped e) {
            // a new match was started or the game was closed
        } catch (RuntimeException e) {
            e.printStackTrace();
            outbox.add(EngineSession.error("Engine error: " + e));
        }
    }

    /** Same check as GameFlow.playHands(): who can still pay the next ante. */
    private int playersWhoCanPlayNextHand() {
        int nextAnte = anteSchedule.getAnte(handsPlayed + 1);
        int n = 0;
        for (Player p : players) if (p.getChips() >= nextAnte) n++;
        return n;
    }

    private String take() {
        try {
            return inbox.take();
        } catch (InterruptedException e) {
            throw new Stopped();
        }
    }

    /** Shared by HumanSeat and BotSeat: show the table, wait for the GUI, return the move. */
    private Action ask(int seat, List<Action> legalActions, PlayerAgent bot, GameState view) {
        if (state.getRound() != lastRound) {
            event += " - public card revealed";
            lastRound = state.getRound();
        }
        Player me = players.get(seat);
        if (legalActions.equals(List.of(Action.CHECK)) && me.getChips() == 0) {
            return Action.CHECK; // all-in: nothing to decide, don't make the player click
        }
        int toCall = highestBet() - me.getCurrentBet();
        legal = legalActions;
        waiting = bot == null ? Waiting.HUMAN : Waiting.BOT;
        publish();
        String command = take();
        waiting = Waiting.NOTHING;
        legal = List.of();
        Action chosen = bot == null
                ? Action.valueOf(command.split("\\s+")[1].toUpperCase())
                : bot.chooseAction(view, legalActions); // the bot only gets its own view of the table
        if (!legalActions.contains(chosen)) throw new IllegalStateException(me.getName() + " chose illegal " + chosen);
        event = me.getName() + " " + switch (chosen) {
            case FOLD -> "folds";
            case CHECK -> "checks";
            case CALL -> toCall >= me.getChips() ? "calls " + me.getChips() + " (all-in)" : "calls " + toCall;
            case RAISE -> "raises by " + rules.getRaiseAmount(state);
        };
        return chosen;
    }

    private class HumanSeat implements PlayerAgent {
        private final int seat;

        HumanSeat(int seat) { this.seat = seat; }

        @Override
        public Action chooseAction(GameState view, List<Action> legalActions) {
            return ask(seat, legalActions, null, view);
        }
    }

    private class BotSeat implements PlayerAgent, HandObserver {
        private final int seat;
        private final PlayerAgent bot;

        BotSeat(int seat, PlayerAgent bot) { this.seat = seat; this.bot = bot; }

        @Override
        public Action chooseAction(GameState view, List<Action> legalActions) {
            return ask(seat, legalActions, bot, view);
        }

        @Override
        public void handFinished(GameState view, int mySeat) {
            if (bot instanceof HandObserver observer) observer.handFinished(view, mySeat); // learning bots
        }
    }

    // ---------------------------------------------------------------- state -> JSON

    private int highestBet() {
        int max = 0;
        for (Player p : players) if (!p.isFolded()) max = Math.max(max, p.getCurrentBet());
        return max;
    }

    private void publish() {
        lastState = stateJson();
        outbox.add(lastState);
    }

    private String stateJson() {
        boolean betting = waiting == Waiting.HUMAN || waiting == Waiting.BOT;
        String phase = betting ? "betting" : waiting == Waiting.MATCH_OVER ? "match_over" : "hand_over";
        int current = state.getCurrentPlayerIndex();
        int nextAnte = anteSchedule.getAnte(handsPlayed + 1);

        StringBuilder sb = new StringBuilder("{\"type\":\"state\"");
        sb.append(",\"phase\":").append(EngineSession.str(phase));
        sb.append(",\"hand\":").append(betting ? handsPlayed + 1 : handsPlayed);
        sb.append(",\"ante\":").append(state.getAnte());
        sb.append(",\"round\":").append(state.getRound() == GameState.Round.PRETURN ? 1 : 2);
        sb.append(",\"pot\":").append(state.getPotTotal());
        sb.append(",\"current\":").append(current);
        sb.append(",\"botTurn\":").append(waiting == Waiting.BOT);
        sb.append(",\"board\":").append(cardJson(state.getCommunityCard()));
        sb.append(",\"toCall\":").append(betting ? Math.max(0, highestBet() - players.get(current).getCurrentBet()) : 0);
        sb.append(",\"raiseSize\":").append(betting ? rules.getRaiseAmount(state) : 0);
        sb.append(",\"event\":").append(EngineSession.str(event));
        sb.append(",\"legal\":[");
        List<Action> l = betting && waiting == Waiting.HUMAN ? legal : List.of();
        for (int i = 0; i < l.size(); i++) sb.append(i > 0 ? "," : "").append(EngineSession.str(l.get(i).name().toLowerCase()));
        sb.append("],\"players\":[");
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            List<Card> cards = p.getHand().getCards();
            // out = not dealt in this hand (couldn't pay the ante), or can't pay the next one when the match is over
            boolean out = cards.isEmpty() || (waiting == Waiting.MATCH_OVER && p.getChips() < nextAnte);
            if (i > 0) sb.append(',');
            sb.append("{\"name\":").append(EngineSession.str(p.getName()))
              .append(",\"type\":").append(EngineSession.str(types[i]))
              .append(",\"isBot\":").append(isBot[i])
              .append(",\"chips\":").append(p.getChips())
              .append(",\"bet\":").append(p.getCurrentBet())
              .append(",\"stackChips\":").append(chipsJson(p.getChips()))   // CHANGED (chips back in GUI)
              .append(",\"betChips\":").append(chipsJson(p.getCurrentBet())) // CHANGED (chips back in GUI)
              .append(",\"won\":").append(betting ? 0 : won[i])
              .append(",\"folded\":").append(p.isFolded() && !cards.isEmpty())
              .append(",\"out\":").append(out)
              .append(",\"card\":").append(cardJson(cards.isEmpty() ? null : cards.get(0)))
              .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    // CHANGED (chips back in GUI): number of 1, 5, 10 and 25 chips for an amount, e.g. 100 -> [10,4,2,2]. The GUI draws the stacks.
    static String chipsJson(int amount) {
        int[] counts = Chips.breakdown(amount);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < counts.length; i++) sb.append(i > 0 ? "," : "").append(counts[i]);
        return sb.append(']').toString();
    }

    /** "Ks" = King of spades. Ranks T(=10) J Q K A, suits d (diamonds) s (spades) c (clubs). The GUI picks the picture. */
    static String cardJson(Card c) {
        if (c == null) return "null";
        String rank = switch (c.getRank()) {
            case JACK -> "J";
            case QUEEN -> "Q";
            case KING -> "K";
            case ACE -> "A";
            case TEN -> "T";
        };
        String suit = switch (c.getSuit()) {
            case DIAMONDS -> "d";
            case SPADES -> "s";
            case CLUBS -> "c";
        };
        return EngineSession.str(rank + suit);
    }
}
