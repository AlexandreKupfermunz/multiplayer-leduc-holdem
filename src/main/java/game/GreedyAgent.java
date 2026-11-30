package game;

import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Hand;
import objects.Player;
import objects.Rank;

import java.util.List;

/**
 * Greedy bot: every turn it picks the action with the best immediate expected value.
 * It does no look-ahead over betting sequences, does not model opponents and does not learn.
 *
 * How it decides:
 * 1. Estimate the probability that it wins the showdown (see estimateWinProbability).
 * 2. Raise if its chance of winning is above its fair share of the pot (1 / active players),
 *    because then every extra chip it puts in has a positive expected value.
 *    It raises at most once per betting round so two greedy bots can't raise each other forever.
 * 3. Otherwise check if that is free, or call if the pot odds are good enough, or fold.
 */
public class GreedyAgent implements PlayerAgent {

    // a pair with the community card is the best hand, only an identical pair can tie it
    private static final double PAIR_WIN_PROBABILITY = 0.95;

    // remembers the last betting round this bot raised in (a new Hand object is created every hand)
    private Hand lastRaiseHand;
    private GameState.Round lastRaiseRound;

    @Override
    public Action chooseAction(GameState state, List<Action> legalActions) {
        Player me = state.getCurrentPlayer();
        Rank myRank = me.getHand().getCards().get(0).getRank();
        Card community = state.getCommunityCard();
        Rank communityRank = (community == null) ? null : community.getRank();

        int activePlayers = countActivePlayers(state);
        double pWin = estimateWinProbability(myRank, communityRank, activePlayers - 1);

        int toCall = highestActiveBet(state) - me.getCurrentBet();
        int pot = state.getPotTotal();

        // stronger than our fair share of the pot -> put more chips in
        boolean raisedAlready = (lastRaiseHand == me.getHand() && lastRaiseRound == state.getRound());
        if (legalActions.contains(Action.RAISE) && !raisedAlready && pWin * activePlayers > 1.0) {
            lastRaiseHand = me.getHand();
            lastRaiseRound = state.getRound();
            return Action.RAISE;
        }

        // nothing to pay, so staying in is free
        if (toCall == 0 && legalActions.contains(Action.CHECK)) {
            return Action.CHECK;
        }

        // calling costs toCall and wins the pot with probability pWin (chips already paid are sunk)
        double expectedValueOfCall = pWin * (pot + toCall) - toCall;
        if (expectedValueOfCall >= 0 && legalActions.contains(Action.CALL)) {
            return Action.CALL;
        }

        if (legalActions.contains(Action.FOLD)) {
            return Action.FOLD;
        }
        
        if (legalActions.contains(Action.CHECK)) {
            return Action.CHECK;
        }

        return legalActions.get(0);
    }

    /**
     * Estimated probability of winning the showdown against the given number of opponents.
     * Opponent cards are unknown, so every rank is assumed to be equally likely for each of them
     * and the opponents are treated as independent.
     * Before the community card is revealed it averages over every community card that could come.
     */
    private double estimateWinProbability(Rank myRank, Rank communityRank, int opponents) {
        Rank[] ranks = Rank.values();

        if (communityRank == null) {
            double total = 0;
            for (Rank possibleCommunity : ranks) {
                total += estimateWinProbability(myRank, possibleCommunity, opponents);
            }
            return total / ranks.length;
        }

        if (myRank == communityRank) {
            return PAIR_WIN_PROBABILITY;
        }

        // one opponent beats us if their card pairs the community card, or has a higher rank than ours
        int ranksAboveUs = 0;
        for (Rank r : ranks) {
            if (r != communityRank && r.getValue() > myRank.getValue()) {
                ranksAboveUs++;
            }
        }
        double pOneOpponentBeatsUs = (1.0 + ranksAboveUs) / ranks.length;
        return Math.pow(1.0 - pOneOpponentBeatsUs, opponents);
    }

    private int countActivePlayers(GameState state) {
        int count = 0;
        for (Player p : state.getPlayers()) {
            if (!p.isFolded()) count++;
        }
        return count;
    }

    private int highestActiveBet(GameState state) {
        int highest = 0;
        for (Player p : state.getPlayers()) {
            if (!p.isFolded()) highest = Math.max(highest, p.getCurrentBet());
        }
        return highest;
    }
}
