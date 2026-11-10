package leduc.bridge;

import java.util.ArrayList;
import java.util.List;

import bots.BotRegistry;
import game.PlayerAgent;

/**
 * Turns one GUI command into one JSON reply. Used by both entry points:
 * {@link leduc.Launcher} (Java starts Godot) and {@link Main} (Godot starts Java).
 *
 *   new <type> <type> [...] [options]   start a match, one player type per seat (2 to 4 seats):
 *                                       human, or a bot from bots.BotRegistry  e.g. "new human humanlike"
 *       options (all optional):  ranks=3|4|5      3 = J Q K, 4 adds the Ace, 5 adds the 10
 *                                suits=2|3        2 = Diamonds + Spades, 3 adds Clubs
 *                                anteevery=N      the ante goes up every N hands (1,2,3,5,10,20), 0 = never
 *                                chips=N          starting chips (default 20, like the console version)
 *   act <fold|check|call|raise>         move of the human whose turn it is
 *   bot                                 let the bot whose turn it is play (the GUI sends this after a short delay)
 *   next                                deal the next hand
 *   state                               re-send the current state
 *   quit
 *
 * The rules and the game loop are the team's code (packages game and objects); see GuiMatch.
 */
public class EngineSession {
    public static final String READY = "{\"type\":\"ready\"}";

    public static final int MAX_PLAYERS = 4;

    private GuiMatch match;

    /**
     * Maps the player types from the menu to computer players; null = a real human at the computer.
     * Every other type is a bot from bots.BotRegistry (the same list the bot tester uses), so a bot
     * added there can be used in the GUI by sending its name, e.g. "new human humanlike".
     * ("randombot" is kept as the old name of the random bot.)
     */
    static PlayerAgent createBot(String type) {
        return switch (type) {
            case "human" -> null;
            case "randombot" -> BotRegistry.create("random");
            default -> BotRegistry.create(type);
        };
    }

    /** Returns the JSON reply, or null when the GUI asked to quit. */
    public String handle(String line) {
        try {
            String[] parts = line.trim().split("\\s+");
            switch (parts[0]) {
                case "new" -> {
                    GuiMatch next = newMatch(parts);
                    if (match != null) match.stop();
                    match = next;
                    return match.start();
                }
                case "act", "bot", "next" -> {
                    return requireMatch().send(line);
                }
                case "state" -> {
                    return requireMatch().lastState();
                }
                case "quit" -> {
                    if (match != null) match.stop();
                    return null;
                }
                default -> throw new IllegalArgumentException("Unknown command: " + parts[0]);
            }
        } catch (Exception e) {
            return error(e.getMessage());
        }
    }

    private static GuiMatch newMatch(String[] parts) {
        List<String> types = new ArrayList<>();
        int ranks = 3, suits = 2, anteEvery = 0, chips = 20;
        for (int i = 1; i < parts.length; i++) {
            String token = parts[i].toLowerCase();
            int eq = token.indexOf('=');
            if (eq < 0) {
                createBot(token); // throws for an unknown type
                types.add(token);
                continue;
            }
            String key = token.substring(0, eq);
            int value = Integer.parseInt(token.substring(eq + 1));
            switch (key) {
                case "ranks" -> ranks = value;
                case "suits" -> suits = value;
                case "anteevery" -> anteEvery = value;
                case "chips" -> chips = value;
                default -> throw new IllegalArgumentException("Unknown option: " + key);
            }
        }
        if (types.size() < 2 || types.size() > MAX_PLAYERS)
            throw new IllegalArgumentException("Need 2 to " + MAX_PLAYERS + " players (send e.g. 'new human randombot')");
        return new GuiMatch(types.toArray(new String[0]), ranks, suits, anteEvery, chips);
    }

    private GuiMatch requireMatch() {
        if (match == null) throw new IllegalStateException("No game started (send e.g. 'new human randombot')");
        return match;
    }

    static String error(String message) {
        return "{\"type\":\"error\",\"message\":" + str(message) + "}";
    }

    static String str(String s) {
        if (s == null) return "null";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }
}
