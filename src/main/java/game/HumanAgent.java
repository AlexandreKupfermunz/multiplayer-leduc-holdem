package game;

import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;

import java.util.List;
import java.util.Scanner;

/**
 * Lets a person choose the action from the console.
 * It shows only the card of the player whose turn it is, so with several humans on one
 * computer the others should look away (it is meant for one human against bots).
 * It must share the Scanner that Main uses, a second Scanner on System.in would lose input.
 */
public class HumanAgent implements PlayerAgent {

    private final Scanner in;

    public HumanAgent(Scanner in) {
        this.in = in;
    }

    @Override
    public Action chooseAction(GameState state, List<Action> legalActions) {
        Player me = state.getCurrentPlayer();
        Card community = state.getCommunityCard();

        int highestBet = 0;
        for (Player p : state.getPlayers()) {
            if (!p.isFolded()) highestBet = Math.max(highestBet, p.getCurrentBet());
        }
        int toCall = highestBet - me.getCurrentBet();

        System.out.println();
        System.out.println("--- " + me.getName() + ", your turn ---");
        System.out.println("Your card:      " + me.getHand().getCards().get(0));
        System.out.println("Community card: " + (community == null ? "not revealed yet" : community));
        System.out.println("Pot: " + state.getPotTotal() + " | your chips: " + me.getChips() + " | to call: " + toCall);

        while (true) {
            System.out.print("Choose " + legalActions + ": ");
            if (!in.hasNextLine()) {
                throw new IllegalStateException("No more input to read an action from.");
            }
            String s = in.nextLine().trim().toUpperCase();

            for (Action a : legalActions) {
                // accept the full name (raise) or the first letter (r)
                if (a.name().equals(s) || a.name().substring(0, 1).equals(s)) {
                    return a;
                }
            }
            System.out.println("That is not a legal action, please try again");
        }
    }
}
