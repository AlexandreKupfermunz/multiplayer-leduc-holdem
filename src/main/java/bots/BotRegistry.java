package bots;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import game.GreedyAgent; // CHANGED (bots in GUI)
import game.PlayerAgent;
import game.RandomAgent;

/**
 * The list of every bot, by name. The bot tester (testing.BotTester) and the GUI both create bots
 * from here, so a bot added here can be tested AND played against.
 *
 * ADD YOUR BOT: one line in the static block below, e.g.
 *     register("mcts", MctsAgent::new);
 * The name: lowercase, no spaces. The class: implements game.PlayerAgent and has a constructor
 * without parameters (see README_BOTS.md).
 *
 * Without registering, a bot can also be tested by its full class name: --bots bots.MyAgent
 */
public final class BotRegistry {

    private static final Map<String, Supplier<PlayerAgent>> BOTS = new LinkedHashMap<>();

    static {
        // ---------------- ADD YOUR BOTS HERE ----------------
        register("random", RandomAgent::new);       // the manual's baseline: a random legal move
        register("humanlike", HumanLikeAgent::new); // reference: plays like an average human
        register("ismcts", IsmctsAgent::new);
        register("qlearning", QLearningAgent::new); // Q-learning (machine learning), see QLearningAgent
        register("greedy", GreedyAgent::new);       // CHANGED (bots in GUI): greedy bot by hand strength (Maria)
        // register("mcts", MctsAgent::new);
        // register("cfr", CfrAgent::new);
        // -----------------------------------------------------
    }

    private BotRegistry() {
    }

    public static void register(String name, Supplier<PlayerAgent> factory) {
        BOTS.put(name.toLowerCase(), factory);
    }

    /** A new instance of the bot with this name, or of the class with this full name (e.g. "bots.MyAgent"). */
    public static PlayerAgent create(String name) {
        Supplier<PlayerAgent> factory = BOTS.get(name.toLowerCase());
        if (factory != null) return factory.get();
        if (name.contains(".")) {
            try {
                Object bot = Class.forName(name).getDeclaredConstructor().newInstance();
                if (bot instanceof PlayerAgent agent) return agent;
                throw new IllegalArgumentException(name + " does not implement game.PlayerAgent");
            } catch (ReflectiveOperationException e) {
                throw new IllegalArgumentException("Cannot create " + name + ": " + e);
            }
        }
        throw new IllegalArgumentException("Unknown bot: " + name + " (known: " + String.join(", ", names()) + ")");
    }

    public static Set<String> names() {
        return BOTS.keySet();
    }
}
