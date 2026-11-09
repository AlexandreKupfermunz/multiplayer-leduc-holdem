package game;

import java.util.ArrayList;
import java.util.List;

import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;

//real implementation of the Leduc Hold'em rules

public class LeducRules implements Rules {

    //raise size is fixed per round: smaller preflop, bigger postflop
    private static final int RAISE_MULTIPLIER_PRETURN = 2;
    private static final int RAISE_MULTIPLIER_POSTTURN = 4;
    // CHANGED (GUI merge): standard Leduc allows at most 2 raises per betting round.
    // Without it two players could keep raising until someone runs out of chips.
    public static final int MAX_RAISES_PER_ROUND = 2;

    @Override
    public List<Action> getLegalActions(GameState state) {
        Player current = state.getCurrentPlayer();
        int highestBet = highestActiveBet(state);
        int toCall = highestBet - current.getCurrentBet();
        List<Action> actions = new ArrayList<>();

        // CHANGED (GUI merge): a player who is all-in (0 chips left) has nothing to decide,
        // they can only wait for the showdown
        if (current.getChips() == 0) {
            actions.add(Action.CHECK);
            return actions;
        }

        actions.add(Action.FOLD);

        if (toCall == 0) {
            //no one has bet more than us yet, we can just pass
            actions.add(Action.CHECK);
        } else {
            actions.add(Action.CALL);
        }

        int raiseAmount = getRaiseAmount(state);
        if (current.getChips() >= toCall + raiseAmount
                && state.getRaisesThisRound() < MAX_RAISES_PER_ROUND) { // CHANGED (GUI merge): raise cap
            actions.add(Action.RAISE);
        }

        return actions;
    }

    @Override
    public void applyAction(GameState state, Action action) {
        Player current = state.getCurrentPlayer();
        int highestBet = highestActiveBet(state);
        int toCall = highestBet - current.getCurrentBet();

        switch (action) {
            case FOLD:
                current.fold();
                // CHANGED (GUI merge): a fold no longer counts as an action. isBettingRoundOver() compares
                // the actions with the number of players still in the hand, and the folder isn't counted
                // there any more. With 3 players "P1 folds, P2 checks" ended the round before P3 could act.
                break;

            case CHECK:
                state.incrementActionsThisRound();
                break;

            case CALL:
            // Cap at what the player actually has this puts them all-in if they can't fully match the bet. Side pots not yet handled (this player may end up "owed" less than a full share on a tie)
            int actualCall = Math.min(toCall, current.getChips());
            current.bet(actualCall);
            state.addToPot(current, actualCall);
            state.incrementActionsThisRound();
            break;

            case RAISE:
                int raiseAmount = getRaiseAmount(state);
                int totalToPutIn = toCall + raiseAmount;
                current.bet(totalToPutIn);
                state.addToPot(current, totalToPutIn);
                state.incrementRaisesThisRound(); // CHANGED (GUI merge): raise cap
                //as there are 3-players, raise means everyone else needs to react again,so we restart the action counter for this round
                state.resetActionsThisRound();
                state.incrementActionsThisRound(); //counts the raiser own action
                break;
        }

        if (!state.onlyOnePlayerLeft()) {
            state.advanceToNextPlayer();
        }
    }

    @Override
    public boolean isBettingRoundOver(GameState state) {
        if (state.onlyOnePlayerLeft()) {
            return true;
        }
        boolean everyoneActed = state.getActionsThisRound() >= countActivePlayers(state);
        boolean betsMatched = allActiveBetsEqual(state);
        return everyoneActed && betsMatched;
    }

    @Override
    public Player determineWinner(GameState state) {
        Card community = state.getCommunityCard();
        Player best = null;
        int bestScore = -1;

        for (Player p : state.getPlayers()) {
            if (p.isFolded()) {
                continue;
            }
            int score = handStrength(p, community);
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        //NOTE: if two players tie exactly, this picks the first one found, Leduc rules would split the pot on a tie (not handled yet)
        // CHANGED (GUI merge): ties are now handled by determineWinners() below, which GameFlow uses
        return best;
    }

    // CHANGED (GUI merge): added. Returns ALL players with the best hand among the contenders,
    // so GameFlow can split the pot on a tie (and pay side pots, see GameFlow).
    @Override
    public List<Player> determineWinners(GameState state, List<Player> contenders) {
        Card community = state.getCommunityCard();
        List<Player> best = new ArrayList<>();
        int bestScore = -1;
        for (Player p : contenders) {
            int score = handStrength(p, community);
            if (score > bestScore) {
                bestScore = score;
                best.clear();
            }
            if (score == bestScore) {
                best.add(p);
            }
        }
        return best;
    }

    //a pair always beats high card
    //we encode "pair" as a big number plus the rank, so it always outranks any non-pair hand, and use the plain rank value when there's no pair
    private int handStrength(Player player, Card community) {
        Card hole = player.getHand().getCards().get(0);
        boolean isPair = hole.getRank() == community.getRank();
        if (isPair) {
            return 1000 + hole.getRank().getValue();
        }
        return hole.getRank().getValue();
    }

    // CHANGED (GUI merge): was private, now public so the GUI can show "Raise 2" on the button
    public int getRaiseAmount(GameState state){
    if (state.getRound() == GameState.Round.PRETURN) {
            return RAISE_MULTIPLIER_PRETURN * state.getAnte();
        }
        return RAISE_MULTIPLIER_POSTTURN * state.getAnte();
    }

    private int highestActiveBet(GameState state) {
        int highest = 0;
        for (Player p : state.getPlayers()) {
            if (!p.isFolded()) {
                highest = Math.max(highest, p.getCurrentBet());
            }
        }
        return highest;
    }

    private int countActivePlayers(GameState state) {
        int count = 0;
        for (Player p : state.getPlayers()) {
            if (!p.isFolded()) {
                count++;
            }
        }
        return count;
    }

    private boolean allActiveBetsEqual(GameState state) {
        int highest = highestActiveBet(state);
        for (Player p : state.getPlayers()) {
            // CHANGED (GUI merge): an all-in player (0 chips) can't put in more, so they don't have to
            // match the others. Before, their lower bet never "matched" and the betting round never ended.
            if (p.isFolded() || p.getChips() == 0) {
                continue;
            }
            // a player who is all-in cannot add more chips, so they must not keep the round open forever
            if (p.getChips() == 0) {
                continue;
            }
            if (p.getCurrentBet() != highest) {
                return false;
            }
        }
        return true;
    }
}