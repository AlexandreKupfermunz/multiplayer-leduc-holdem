package bots;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import game.HandObserver;
import game.PlayerAgent;
import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;
import objects.Rank;

/**
 * HUMAN REFERENCE: a bot that plays like an AVERAGE (recreational) human player, so the team's bots can
 * be tested against human-like play thousands of times without a person at the computer.
 *
 * What research says about how average people play poker (links in README_BOTS.md):
 *  [1] Rapoport, Erev, Abraham & Olson (1997): in a simplified poker game, people BLUFF TOO LITTLE and
 *      CALL TOO OFTEN compared with the optimal (equilibrium) strategy.
 *  [2] Van Essen & Wooders (2015): novices call too often and are further from optimal play than
 *      experienced players; people are not consistent (big differences, mixed choices).
 *  [3] Population statistics of low-stakes players (poker tracking software, training sites):
 *      "loose-passive". They play many hands but mostly CALL instead of raising. Aggression factor
 *      AF = raises / calls is about 1.5 or less (winning players: 2 to 3.5).
 *  [4] Smith, Levere & Kurtzman (2009): after LOSING A BIG POT, players play looser (fold less) and more
 *      aggressively during the next hands, hoping to win the loss back. They tracked the next 12 hands.
 *  [5] Palomaki, Laakasuo & Salmela (2013, 2014): this "tilt" after big losses is common, even among
 *      experienced players.
 *
 * How it decides, like a person and not like a computer:
 *  1. It does not compute exact odds. It puts its hand in a simple category (see strength()):
 *        MONSTER  round 2: my card pairs the community card
 *        STRONG   round 1: one of the highest cards of the deck (K in the standard deck, A and K with 5 ranks)
 *        MEDIUM   round 1: a middle card / round 2: no pair, but only a pair can beat me
 *        WEAK     everything else
 *  2. It picks an action AT RANDOM with the probabilities in the tables below (people are not consistent).
 *     The tables make it call a lot, fold reluctantly, raise mostly with good cards and bluff rarely [1-3].
 *  3. Small adjustments: more opponents -> fewer bluffs, a bet that risks most of its chips -> folds more
 *     with weak cards, and after a big loss it goes on TILT for 12 hands [4, 5].
 *
 * Measured with the bot tester ("standard" preset, against itself), compared with the optimal
 * (equilibrium) strategy of standard Leduc Hold'em, computed with CFR+ (see README_BOTS.md):
 *                         humanlike   optimal
 *    folds to a bet          30%        42%     -> calls too often      [1, 2]
 *    bluffs (weak, unbet)     7%        13.5%   -> bluffs too little    [1]
 *    AF (raises / calls)     1.6        2.5     -> passive              [3]
 * A simple tight-aggressive bot beats it clearly, as disciplined players beat average ones.
 */
public class HumanLikeAgent implements PlayerAgent, HandObserver {

    public enum Strength { WEAK, MEDIUM, STRONG, MONSTER }

    // Index = Strength.ordinal():                        WEAK  MEDIUM STRONG MONSTER
    /** Nobody has bet yet: chance to bet/raise (else check). WEAK = bluff, rare [1]. */
    private static final double[] RAISE_WHEN_FREE       = {0.07, 0.18, 0.45, 0.65};
    /** Facing a bet: chance to fold. Low: people call too much [1, 2, 3]. */
    private static final double[] FOLD_WHEN_BET         = {0.55, 0.15, 0.03, 0.00};
    /** Facing a bet: chance to raise (re-raise). Low: passive [3]. The rest of the time it calls. */
    private static final double[] RAISE_WHEN_BET        = {0.03, 0.06, 0.25, 0.50};

    /** Tilt [4]: a loss of at least a third of my chips, or of 10 antes, counts as a big loss... */
    private static final double BIG_LOSS_SHARE = 1.0 / 3.0;
    private static final int BIG_LOSS_ANTES = 10;
    /** ...and changes how I play for the next 12 hands (the window used by Smith et al.) */
    private static final int TILT_HANDS = 12;
    private static final double TILT_FOLD_FACTOR = 0.5;   // looser: folds half as often
    private static final double TILT_RAISE_FACTOR = 1.5;  // more aggressive: raises 50% more

    private final Random random;
    private int tiltHandsLeft;

    public HumanLikeAgent() {
        this(new Random());
    }

    public HumanLikeAgent(Random random) {
        this.random = random;
    }

    @Override
    public Action chooseAction(GameState view, List<Action> legalActions) {
        if (legalActions.size() == 1) return legalActions.get(0); // e.g. all-in: only CHECK
        Player me = view.getCurrentPlayer();
        Card myCard = me.getHand().getCards().get(0);
        Strength s = strength(view, myCard);
        int toCall = highestBet(view) - me.getCurrentBet();
        boolean tilted = tiltHandsLeft > 0;

        double fold, raise;
        if (toCall == 0) {
            fold = 0; // nobody folds when checking is free
            raise = RAISE_WHEN_FREE[s.ordinal()];
        } else {
            fold = FOLD_WHEN_BET[s.ordinal()];
            raise = RAISE_WHEN_BET[s.ordinal()];
            if (view.getCommunityCard() != null && s == Strength.WEAK) fold += 0.08; // round 2 bets are bigger
            if (toCall * 2 > me.getChips() && s.ordinal() <= Strength.MEDIUM.ordinal()) fold += 0.15; // risks most of my chips
        }
        int extraOpponents = opponentsInHand(view) - 1;
        if (s == Strength.WEAK) {
            raise *= Math.pow(0.5, extraOpponents); // bluffing into several players feels risky
            fold += 0.05 * extraOpponents;
        }
        if (tilted) {
            fold *= TILT_FOLD_FACTOR;
            raise *= TILT_RAISE_FACTOR;
        }

        double r = random.nextDouble();
        Action wanted;
        if (r < fold) wanted = Action.FOLD;
        else if (r < fold + raise) wanted = Action.RAISE;
        else wanted = toCall == 0 ? Action.CHECK : Action.CALL;

        if (legalActions.contains(wanted)) return wanted;
        // e.g. the raise limit is reached: call/check instead
        if (legalActions.contains(Action.CALL)) return Action.CALL;
        if (legalActions.contains(Action.CHECK)) return Action.CHECK;
        return legalActions.get(0);
    }

    /** Tilt bookkeeping: did I just lose a big pot? */
    @Override
    public void handFinished(GameState view, int mySeat) {
        Player me = view.getPlayers().get(mySeat);
        if (tiltHandsLeft > 0) tiltHandsLeft--;
        if (me.getHand().getCards().isEmpty() || !lostHand(view, mySeat)) return;
        int lost = me.getCurrentBet();
        int hadAtStart = me.getChips() + lost;
        if (lost >= BIG_LOSS_SHARE * hadAtStart || lost >= BIG_LOSS_ANTES * view.getAnte()) {
            tiltHandsLeft = TILT_HANDS;
        }
    }

    boolean isTilted() {
        return tiltHandsLeft > 0;
    }

    /** The simple categories a person uses instead of exact odds (the bot tester also uses it for "Bluff %"). */
    public static Strength strength(GameState view, Card myCard) {
        List<Integer> values = rankValuesInDeck(view.getNumRanks());
        int mine = myCard.getRank().getValue();
        Card board = view.getCommunityCard();
        if (board == null) { // round 1: how high is my card compared to the others in the deck?
            double relative = (double) values.indexOf(mine) / (values.size() - 1);
            if (relative >= 0.75) return Strength.STRONG;
            if (relative >= 0.4) return Strength.MEDIUM;
            return Strength.WEAK;
        }
        if (board.getRank() == myCard.getRank()) return Strength.MONSTER;
        // round 2 without a pair: can a higher single card beat me? (the board's rank only matters as a pair)
        for (int v : values) {
            if (v > mine && v != board.getRank().getValue()) return Strength.WEAK;
        }
        return Strength.MEDIUM;
    }

    /** Values of the ranks in this deck, lowest first (the deck uses the first numRanks ranks of Rank). */
    private static List<Integer> rankValuesInDeck(int numRanks) {
        List<Integer> values = new ArrayList<>();
        Rank[] ranks = Rank.values();
        for (int i = 0; i < numRanks; i++) values.add(ranks[i].getValue());
        values.sort(null);
        return values;
    }

    private static int highestBet(GameState view) {
        int max = 0;
        for (Player p : view.getPlayers()) {
            if (!p.isFolded()) max = Math.max(max, p.getCurrentBet());
        }
        return max;
    }

    private static int opponentsInHand(GameState view) {
        int n = 0;
        for (Player p : view.getPlayers()) {
            if (!p.isFolded() && p != view.getCurrentPlayer()) n++;
        }
        return Math.max(1, n);
    }

    /** I folded, or the showdown shows a better hand than mine. */
    private static boolean lostHand(GameState view, int mySeat) {
        Player me = view.getPlayers().get(mySeat);
        if (me.isFolded()) return true;
        if (view.getRound() != GameState.Round.SHOWDOWN) return false; // everyone else folded: I won
        Card board = view.getCommunityCard();
        int myScore = score(me.getHand().getCards().get(0), board);
        for (Player p : view.getPlayers()) {
            if (p == me || p.isFolded() || p.getHand().getCards().isEmpty()) continue;
            if (score(p.getHand().getCards().get(0), board) > myScore) return true;
        }
        return false;
    }

    private static int score(Card card, Card board) {
        return (card.getRank() == board.getRank() ? 1000 : 0) + card.getRank().getValue();
    }
}
