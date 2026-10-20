package game;

import objects.Action;
import objects.GameState;
import objects.Player;

import java.util.List;
/**
 * interface for the rules, does not include the logic
 */

public interface Rules {

    List<Action> getLegalActions(GameState state);

    void applyAction(GameState state, Action action);

    boolean isBettingRoundOver(GameState state);

    Player determineWinner(GameState state);

    // CHANGED (GUI merge): added so a tie can split the pot. contenders = the players that can win
    // this (part of the) pot. The default keeps old Rules classes (PlaceholderRules) working.
    default List<Player> determineWinners(GameState state, List<Player> contenders) {
        Player winner = determineWinner(state);
        return contenders.contains(winner) ? List.of(winner) : contenders;
    }
}
