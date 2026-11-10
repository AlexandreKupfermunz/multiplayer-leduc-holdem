package testing;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import bots.BotRegistry;

/**
 * Testing environment for the bots, without the GUI. Plays many games and prints the results.
 *
 *   java -cp godot/engine/leduc-holdem.jar testing.BotTester [options]
 *
 * Examples:
 *   testing.BotTester                                   every registered bot vs humanlike, "standard" preset
 *   testing.BotTester --bots mcts,cfr                   only these bots
 *   testing.BotTester --bots mcts --preset 3players     another preset
 *   testing.BotTester --bots mcts --chips 50 --games 500  your own parameters (override the preset)
 *   testing.BotTester --suite                           every preset, with a summary table at the end
 *   testing.BotTester --help                            all options
 *
 * See README_BOTS.md for how to add a bot and how to read the results.
 */
public final class BotTester {

    /** The recommended test settings (see README_BOTS.md for why). */
    static final Map<String, TestConfig> PRESETS = new LinkedHashMap<>();

    static {
        preset("standard", "Standard Leduc Hold'em of the research papers: 2 players, 6 cards, constant ante 1, "
                + "deep stacks (100 antes) so the stack size almost never limits the betting", c -> { });
        preset("short", "Short stacks like the GUI's default game (20 chips): all-ins and survival matter",
                c -> c.chips = 20);
        preset("3players", "3 players, 6 cards, deep stacks", c -> c.players = 3);
        preset("4players", "4 players, 6 cards, deep stacks", c -> c.players = 4);
        preset("bigdeck", "Biggest deck of the menu: 5 ranks x 3 suits = 15 cards, 2 players", c -> {
            c.ranks = 5;
            c.suits = 3;
        });
        preset("tournament", "3 players, 50 chips, the ante goes up every 10 hands (1, 2, 3, 5, 10, 20)", c -> {
            c.players = 3;
            c.chips = 50;
            c.anteEvery = 10;
        });
    }

    private static void preset(String name, String description, java.util.function.Consumer<TestConfig> setup) {
        TestConfig c = new TestConfig();
        c.name = name;
        c.description = description;
        setup.accept(c);
        PRESETS.put(name, c);
    }

    private static final PrintStream OUT = System.out;
    /** Width of the bot name column (grows for long names such as bots.MyAgent). */
    private static int nameWidth = 12;
    private static String resultsFile = "results.csv";

    public static void main(String[] args) {
        Locale.setDefault(Locale.US); // "12.5" not "12,5"
        try {
            run(args);
        } catch (IllegalArgumentException e) {
            OUT.println("Error: " + e.getMessage());
            OUT.println("Use --help to see the options.");
            System.exit(1);
        }
    }

    private static void run(String[] args) {
        Map<String, String> options = parse(args);
        resultsFile = options.getOrDefault("out", "results.csv");
        if (options.containsKey("help")) {
            printHelp();
            return;
        }
        if (options.containsKey("list")) {
            OUT.println("Bots:    " + String.join(", ", BotRegistry.names()));
            OUT.println("Presets:");
            PRESETS.forEach((name, c) -> OUT.printf("  %-11s %s%n", name, c.description));
            return;
        }

        List<String> bots = options.containsKey("bots")
                ? Arrays.asList(options.get("bots").split(","))
                : new ArrayList<>(BotRegistry.names());
        for (String bot : bots) {
            BotRegistry.create(bot.trim()); // fail early on a typo
            nameWidth = Math.max(nameWidth, bot.trim().length() + 4);
        }

        List<TestConfig> configs = new ArrayList<>();
        if (options.containsKey("suite")) {
            for (TestConfig preset : PRESETS.values()) configs.add(apply(preset.copy(), options));
        } else {
            String presetName = options.getOrDefault("preset", "standard");
            TestConfig preset = PRESETS.get(presetName);
            if (preset == null) throw new IllegalArgumentException("Unknown preset: " + presetName + " (see --list)");
            configs.add(apply(preset.copy(), options));
        }

        Map<String, Map<String, BotStats>> summary = new LinkedHashMap<>();
        for (TestConfig cfg : configs) {
            Map<String, BotStats> results = runConfig(cfg, bots);
            summary.put(cfg.name, results);
        }
        if (configs.size() > 1) printSuiteSummary(summary, bots);
    }

    /** Command line options override the preset. */
    private static TestConfig apply(TestConfig c, Map<String, String> o) {
        boolean custom = false;
        for (String key : List.of("players", "ranks", "suits", "chips", "ante", "ante-every", "games", "max-hands", "seed", "opponent")) {
            if (o.containsKey(key)) custom = true;
        }
        c.players = intOption(o, "players", c.players);
        c.ranks = intOption(o, "ranks", c.ranks);
        c.suits = intOption(o, "suits", c.suits);
        c.chips = intOption(o, "chips", c.chips);
        c.ante = intOption(o, "ante", c.ante);
        c.anteEvery = intOption(o, "ante-every", c.anteEvery);
        c.games = intOption(o, "games", c.games);
        c.maxHands = intOption(o, "max-hands", c.maxHands);
        c.seed = o.containsKey("seed") ? Long.parseLong(o.get("seed")) : c.seed;
        c.opponent = o.getOrDefault("opponent", c.opponent);
        c.freshBots = o.containsKey("fresh-bots");
        if (custom) c.name = c.name + "*"; // * = changed by the command line
        c.validate();
        BotRegistry.create(c.opponent);
        return c;
    }

    private static Map<String, BotStats> runConfig(TestConfig cfg, List<String> bots) {
        int roundedGames = (cfg.games + cfg.players - 1) / cfg.players * cfg.players;
        if (roundedGames != cfg.games) cfg.games = roundedGames; // every deal from every seat
        printHeader(cfg);

        Map<String, BotStats> results = new LinkedHashMap<>();
        Map<String, BotStats> opponents = new LinkedHashMap<>();
        PrintStream silent = new PrintStream(OutputStream.nullOutputStream());
        for (String bot : bots) {
            bot = bot.trim();
            long start = System.nanoTime();
            OUT.printf("  playing %-12s ", bot);
            int[] lastPercent = {0};
            System.setOut(silent); // GameFlow prints every move; that would be millions of lines
            MatchRunner.Result r;
            try {
                r = new MatchRunner(cfg).run(bot, played -> {
                    int percent = (int) (100L * played / cfg.games);
                    if (percent / 10 > lastPercent[0] / 10) {
                        OUT.print(".");
                        lastPercent[0] = percent;
                    }
                });
            } finally {
                System.setOut(OUT);
            }
            OUT.printf(" %.1f s%n", (System.nanoTime() - start) / 1e9);
            results.put(bot, r.bot());
            opponents.put(bot, r.opponents());
        }
        printResults(cfg, results, opponents);
        Results logger = new Results(resultsFile);
        results.forEach((bot, stats) -> logger.log(cfg, bot, stats));
        return results;
    }

    // ------------------------------------------------------------------ output

    private static void printHeader(TestConfig cfg) {
        OUT.println();
        OUT.println("=".repeat(100));
        OUT.println("TEST: " + cfg.name + (cfg.description.isEmpty() ? "" : "  -  " + cfg.description));
        OUT.println("=".repeat(100));
        OUT.printf("Players    : %d  (tested bot + %d x %s)%n", cfg.players, cfg.players - 1, cfg.opponent);
        OUT.printf("Deck       : %s%n", cfg.deckText());
        OUT.printf("Chips      : %d at the start%n", cfg.chips);
        OUT.printf("Ante       : %s; raises: %d in round 1, %d in round 2, max 2 per round%n",
                cfg.anteText(), 2 * cfg.ante, 4 * cfg.ante);
        OUT.printf("Games      : %d per bot (every deal played from every seat; same cards for every bot)%n", cfg.games);
        OUT.printf("A game     : until one player has all the chips, or %d hands (then most chips wins)%n", cfg.maxHands);
        OUT.printf("Seed       : %d%s%n", cfg.seed, cfg.freshBots ? "   (new bot objects every game)" : "");
        OUT.println();
    }

    private static void printResults(TestConfig cfg, Map<String, BotStats> results, Map<String, BotStats> opponents) {
        double fair = 100.0 / cfg.players;
        OUT.println();
        OUT.println("RESULTS (a fair share of the wins is " + String.format("%.1f%%", fair)
                + "; antes/100 = chips won per 100 hands, divided by the ante)");
        OUT.printf("%-" + nameWidth + "s %6s %6s %6s %7s %15s %16s %9s %8s%n",
                "Bot", "Games", "Wins", "Draws", "Win %", "95% interval", "Antes/100", "Hands/g", "Stopped");
        for (Map.Entry<String, BotStats> e : results.entrySet()) {
            BotStats s = e.getValue();
            double[] ci = s.winRateInterval();
            OUT.printf("%-" + nameWidth + "s %6d %6d %6d %6.1f%% %6.1f - %5.1f%% %+8.1f +-%5.1f %9.1f %8d%n",
                    e.getKey(), s.games, s.wins, s.draws, 100 * s.winRate(), 100 * ci[0], 100 * ci[1],
                    s.antesPer100(), s.antesPer100Margin(), (double) s.handsInGames / Math.max(1, s.games),
                    s.gamesStoppedAtMaxHands);
        }

        OUT.println();
        OUT.println("PLAYING STYLE (moves of the tested bot; AF = raises/calls; Fold/bet = folds when facing a bet;");
        OUT.println("               Bluff = raises with a weak hand when nobody had bet; VPIP = hands where it called or raised;");
        OUT.println("               Showdown = hands it reached the showdown; Won SD = showdowns where it won chips)");
        printStyleHeader();
        results.forEach((bot, s) -> printStyle(bot, s));
        OUT.println("Opponents (" + cfg.opponent + "), for comparison:");
        opponents.forEach((bot, s) -> printStyle("  vs " + bot, s));

        OUT.println();
        OUT.println("VERDICT");
        for (Map.Entry<String, BotStats> e : results.entrySet()) {
            BotStats s = e.getValue();
            double[] ci = s.winRateInterval();
            String verdict;
            if (100 * ci[0] > fair) verdict = "BETTER than " + cfg.opponent + " (wins more than a fair share, 95% sure)";
            else if (100 * ci[1] < fair) verdict = "WORSE than " + cfg.opponent + " (wins less than a fair share, 95% sure)";
            else verdict = "no clear difference with " + cfg.opponent + " (play more games to be sure)";
            OUT.printf("  %-" + nameWidth + "s %s%n", e.getKey(), verdict);
            if (s.illegalMoves > 0 || s.errors > 0) {
                OUT.printf("  %-" + nameWidth + "s WARNING: %d illegal moves and %d exceptions (replaced by check/fold)%s%n",
                        "", s.illegalMoves, s.errors, s.firstError == null ? "" : "; first: " + s.firstError);
            }
        }
        if (results.size() > 1) {
            OUT.println();
            OUT.println("RANKING (by antes/100, the most precise measure; win % in brackets)");
            List<Map.Entry<String, BotStats>> sorted = new ArrayList<>(results.entrySet());
            sorted.sort((a, b) -> Double.compare(b.getValue().antesPer100(), a.getValue().antesPer100()));
            for (int i = 0; i < sorted.size(); i++) {
                BotStats s = sorted.get(i).getValue();
                OUT.printf("  %d. %-" + nameWidth + "s %+8.1f antes/100  (%.1f%% wins)%n", i + 1, sorted.get(i).getKey(),
                        s.antesPer100(), 100 * s.winRate());
            }
        }
    }

    private static void printStyleHeader() {
        OUT.printf("%-" + (nameWidth + 4) + "s %7s %7s %7s %7s %5s %9s %6s %6s %9s %7s %9s%n",
                "Bot", "Fold%", "Check%", "Call%", "Raise%", "AF", "Fold/bet", "Bluff", "VPIP", "Showdown", "Won SD", "ms/move");
    }

    private static void printStyle(String name, BotStats s) {
        OUT.printf("%-" + (nameWidth + 4) + "s %6.1f%% %6.1f%% %6.1f%% %6.1f%% %5.2f %8.1f%% %5.1f%% %5.1f%% %8.1f%% %6.1f%% %9.3f%n",
                name, s.share(s.folds, s.decisions), s.share(s.checks, s.decisions), s.share(s.calls, s.decisions),
                s.share(s.raises, s.decisions), s.aggression(), s.share(s.foldedToBet, s.facedBet),
                s.share(s.bluffs, s.weakUnopposed), s.share(s.voluntaryHands, s.hands), s.share(s.showdowns, s.hands), s.share(s.showdownWins, s.showdowns),
                s.millisPerDecision());
    }

    private static void printSuiteSummary(Map<String, Map<String, BotStats>> summary, List<String> bots) {
        OUT.println();
        OUT.println("=".repeat(100));
        OUT.println("SUITE SUMMARY: win % (antes/100) per test");
        OUT.println("=".repeat(100));
        StringBuilder header = new StringBuilder(String.format("%-" + nameWidth + "s", "Bot"));
        summary.keySet().forEach(name -> header.append(String.format(" %18s", name)));
        OUT.println(header);
        for (String bot : bots) {
            StringBuilder row = new StringBuilder(String.format("%-" + nameWidth + "s", bot.trim()));
            for (Map<String, BotStats> results : summary.values()) {
                BotStats s = results.get(bot.trim());
                row.append(String.format(" %8.1f%% (%+6.1f)", 100 * s.winRate(), s.antesPer100()));
            }
            OUT.println(row);
        }
    }

    private static void printHelp() {
        OUT.println("""
                Leduc Hold'em bot tester: plays many games without the GUI and prints the results.

                Usage: java -cp godot/engine/leduc-holdem.jar testing.BotTester [options]

                  --bots a,b,c        bots to test (default: every bot in bots.BotRegistry)
                                      a bot can also be given by its full class name, e.g. bots.MyAgent
                  --opponent NAME     who they play against (default: humanlike)
                  --preset NAME       standard (default), short, 3players, 4players, bigdeck, tournament
                  --suite             run every preset, then print a summary table
                  --list              show the bots and presets

                  Parameters (they change the preset):
                  --players N         2 to 4 (the tested bot + N-1 opponents)
                  --ranks N           3 = J Q K, 4 = + A, 5 = + 10
                  --suits N           2 = Diamonds + Spades, 3 = + Clubs
                  --chips N           starting chips
                  --ante N            starting ante (raises are 2 x ante, then 4 x ante)
                  --ante-every N      the ante goes up (x1,2,3,5,10,20) every N hands, 0 = never
                  --games N           games per bot (rounded up to a multiple of the players)
                  --max-hands N       stop a game after N hands (most chips wins)
                  --seed N            other seed = other cards
                  --fresh-bots        new bot objects every game (default: the same objects, so bots can learn)
                """);
    }

    // ------------------------------------------------------------------ command line

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) throw new IllegalArgumentException("Unexpected argument: " + a);
            String key = a.substring(2);
            String value = "true";
            int eq = key.indexOf('=');
            if (eq >= 0) {
                value = key.substring(eq + 1);
                key = key.substring(0, eq);
            } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                value = args[++i];
            }
            options.put(key.toLowerCase(), value);
        }
        return options;
    }

    private static int intOption(Map<String, String> o, String key, int defaultValue) {
        if (!o.containsKey(key)) return defaultValue;
        try {
            return Integer.parseInt(o.get(key));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + key + " needs a number, got: " + o.get(key));
        }
    }
}
