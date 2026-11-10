package testing;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntConsumer;

import bots.BotRegistry;
import bots.HumanLikeAgent;
import game.AnteSchedule;
import game.GameFlow;
import game.HandObserver;
import game.LeducRules;
import game.PlayerAgent;
import objects.Action;
import objects.GameState;
import objects.Player;

/**
 * Plays the games of one test: the tested bot against (players - 1) opponents, with the team's engine
 * (GameState + LeducRules + GameFlow), exactly like the real game but without the GUI.
 *
 * Fairness (the "duplicate" method of the Annual Computer Poker Competition):
 *  - game g uses the cards of deal number g / players, and the tested bot sits in seat g % players.
 *    So every deal is played once from every seat: good or bad cards are shared out evenly.
 *  - the deals only depend on the seed, so every tested bot gets exactly the same cards.
 */
final class MatchRunner {

    record Result(BotStats bot, BotStats opponents) {
    }

    private final TestConfig cfg;

    MatchRunner(TestConfig cfg) {
        this.cfg = cfg;
    }

    /** progress receives the number of games played so far. */
    Result run(String botName, IntConsumer progress) {
        BotStats botStats = new BotStats();
        BotStats opponentStats = new BotStats();
        Recorder bot = null;
        List<Recorder> opponents = new ArrayList<>();
        for (int g = 0; g < cfg.games; g++) {
            if (bot == null || cfg.freshBots) { // by default the same objects play every game, so they can learn
                bot = new Recorder(BotRegistry.create(botName), botStats);
                opponents.clear();
                for (int i = 1; i < cfg.players; i++) opponents.add(new Recorder(BotRegistry.create(cfg.opponent), opponentStats));
            }
            int botSeat = g % cfg.players;
            long dealSeed = cfg.seed * 1_000_003L + g / cfg.players;
            Recorder[] seats = new Recorder[cfg.players];
            seats[botSeat] = bot;
            for (int i = 1; i < cfg.players; i++) seats[(botSeat + i) % cfg.players] = opponents.get(i - 1);
            playGame(seats, dealSeed, botSeat, botStats, opponentStats);
            progress.accept(g + 1);
        }
        return new Result(botStats, opponentStats);
    }

    private void playGame(Recorder[] seats, long dealSeed, int botSeat, BotStats botStats, BotStats opponentStats) {
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < seats.length; i++) players.add(new Player("Player " + (i + 1), cfg.chips));
        GameState state = new GameState(players, cfg.ranks, cfg.suits, new Random(dealSeed));
        AnteSchedule antes = cfg.anteSchedule();
        GameFlow flow = new GameFlow(state, new LeducRules(), seats, antes);

        int hands = 0;
        // the game ends when only one player can pay the ante, or when the tested bot is out (its result is known)
        while (hands < cfg.maxHands && canPayAnte(players, antes.getAnte(hands + 1)) >= 2
                && players.get(botSeat).getChips() >= antes.getAnte(hands + 1)) {
            int[] before = new int[seats.length];
            for (int i = 0; i < seats.length; i++) {
                before[i] = players.get(i).getChips();
                seats[i].voluntary = false;
            }
            flow.playHand();
            hands++;
            boolean showdown = state.getRound() == GameState.Round.SHOWDOWN;
            for (int i = 0; i < seats.length; i++) {
                Player p = players.get(i);
                if (p.getHand().getCards().isEmpty()) continue; // sat out (couldn't pay the ante)
                int won = p.getChips() - before[i];
                seats[i].stats.handResult((double) won / state.getAnte(), won, seats[i].voluntary,
                        showdown && !p.isFolded(), won > 0);
            }
        }
        int nextAnte = antes.getAnte(hands + 1);
        boolean botOut = players.get(botSeat).getChips() < nextAnte;
        boolean finished = botOut || canPayAnte(players, nextAnte) < 2;

        // winner: the last player who can still play, or (stopped at maxHands) the one with the most chips.
        // If the tested bot is out, an opponent wins (which one doesn't matter here).
        int best = -1;
        boolean tie = false;
        for (int i = 0; i < players.size(); i++) {
            int chips = players.get(i).getChips();
            if (best < 0 || chips > players.get(best).getChips()) { best = i; tie = false; }
            else if (chips == players.get(best).getChips()) tie = true;
        }
        if (botOut) {
            tie = false;
            if (best == botSeat) best = (botSeat + 1) % players.size();
        }
        botStats.games++;
        botStats.handsInGames += hands;
        if (!finished) botStats.gamesStoppedAtMaxHands++;
        if (tie) botStats.draws++;
        else if (best == botSeat) botStats.wins++;
        opponentStats.games++;
        opponentStats.handsInGames += hands;
        if (!tie && best != botSeat) opponentStats.wins++;
    }

    private static int canPayAnte(List<Player> players, int ante) {
        int n = 0;
        for (Player p : players) if (p.getChips() >= ante) n++;
        return n;
    }

    /**
     * Wraps a bot: counts and times its moves, and protects the game from mistakes.
     * An illegal move or an exception is counted and replaced by CHECK (or FOLD if checking isn't allowed).
     */
    static final class Recorder implements PlayerAgent, HandObserver {
        final PlayerAgent bot;
        final BotStats stats;
        boolean voluntary; // called or raised in the current hand

        Recorder(PlayerAgent bot, BotStats stats) {
            this.bot = bot;
            this.stats = stats;
        }

        @Override
        public Action chooseAction(GameState view, List<Action> legalActions) {
            Player me = view.getCurrentPlayer();
            int highest = 0;
            for (Player p : view.getPlayers()) if (!p.isFolded()) highest = Math.max(highest, p.getCurrentBet());
            boolean facingBet = highest > me.getCurrentBet();

            Action action = null;
            long start = System.nanoTime();
            try {
                action = bot.chooseAction(view, List.copyOf(legalActions));
            } catch (RuntimeException e) {
                stats.errors++;
                if (stats.firstError == null) stats.firstError = e.toString();
            }
            stats.nanos += System.nanoTime() - start;
            if (action == null || !legalActions.contains(action)) {
                if (action != null) stats.illegalMoves++;
                action = legalActions.contains(Action.CHECK) ? Action.CHECK : Action.FOLD;
            }

            stats.decisions++;
            switch (action) {
                case FOLD -> stats.folds++;
                case CHECK -> stats.checks++;
                case CALL -> stats.calls++;
                case RAISE -> stats.raises++;
            }
            if (facingBet) {
                stats.facedBet++;
                if (action == Action.FOLD) stats.foldedToBet++;
            }
            if (action == Action.CALL || action == Action.RAISE) voluntary = true;
            if (!facingBet && HumanLikeAgent.strength(view, me.getHand().getCards().get(0)) == HumanLikeAgent.Strength.WEAK) {
                stats.weakUnopposed++;
                if (action == Action.RAISE) stats.bluffs++;
            }
            return action;
        }

        @Override
        public void handFinished(GameState view, int mySeat) {
            if (bot instanceof HandObserver observer) {
                try {
                    observer.handFinished(view, mySeat);
                } catch (RuntimeException e) {
                    stats.errors++;
                    if (stats.firstError == null) stats.firstError = e.toString();
                }
            }
        }
    }
}
