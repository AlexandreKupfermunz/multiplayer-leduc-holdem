package game;

import objects.GameState;
import objects.Player;

import java.util.ArrayList;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        List<Player> players = new ArrayList<>();
        players.add(new Player("Alice", 20));
        players.add(new Player("Bob", 20));

        GameState state = new GameState(players);
        Rules rules = new PlaceholderRules(); // replace with actual rules implementation
        PlayerAgent[] agents = { new RandomAgent(), new RandomAgent() };

        GameFlow flow = new GameFlow(state, rules, agents);
        flow.playHands(10);

        System.out.println("Final chips:");
        for (Player p : players) {
            System.out.println("  " + p.getName() + ": " + p.getChips());
        }
    }
}
