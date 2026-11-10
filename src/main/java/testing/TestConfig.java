package testing;

import game.AnteSchedule;
import objects.Rank;
import objects.Suit;

/** The parameters of one test run (see BotTester for the command line options and the presets). */
final class TestConfig {
    /** Same ante levels as the console version (game.Main), multiplied by the starting ante. */
    static final int[] ANTE_LEVELS = {1, 2, 3, 5, 10, 20};

    String name = "custom";
    String description = "";
    int players = 2;        // 2 to 4: the tested bot + (players - 1) opponents
    int ranks = 3;          // 3 = J Q K, 4 = + A, 5 = + 10
    int suits = 2;          // 2 = Diamonds + Spades, 3 = + Clubs
    int chips = 100;        // starting chips of every player
    int ante = 1;           // starting ante (raises are 2 x ante in round 1, 4 x ante in round 2)
    int anteEvery = 0;      // the ante goes up (x1, 2, 3, 5, 10, 20) every N hands; 0 = never
    int games = 2000;       // games per tested bot
    int maxHands = 1000;    // a game is stopped after this many hands: most chips wins
    long seed = 42;         // same seed = same cards = same results (for bots without randomness)
    String opponent = "humanlike";
    boolean freshBots = false; // true: new bot objects every game (no learning between games)

    TestConfig copy() {
        TestConfig c = new TestConfig();
        c.name = name; c.description = description; c.players = players; c.ranks = ranks; c.suits = suits;
        c.chips = chips; c.ante = ante; c.anteEvery = anteEvery; c.games = games; c.maxHands = maxHands;
        c.seed = seed; c.opponent = opponent; c.freshBots = freshBots;
        return c;
    }

    AnteSchedule anteSchedule() {
        if (anteEvery <= 0) return AnteSchedule.constant(ante);
        int[] levels = new int[ANTE_LEVELS.length];
        for (int i = 0; i < levels.length; i++) levels[i] = ANTE_LEVELS[i] * ante;
        return new AnteSchedule(levels, anteEvery);
    }

    void validate() {
        check(players >= 2 && players <= 4, "--players must be 2 to 4");
        check(ranks >= 3 && ranks <= Rank.values().length, "--ranks must be 3 to " + Rank.values().length);
        check(suits >= 2 && suits <= Suit.values().length, "--suits must be 2 to " + Suit.values().length);
        check(players + 1 <= ranks * suits, "not enough cards for " + players + " players");
        check(ante >= 1, "--ante must be at least 1");
        check(chips >= ante, "--chips must be at least the ante");
        check(anteEvery >= 0, "--ante-every must be 0 or more");
        check(games >= 1, "--games must be at least 1");
        check(maxHands >= 1, "--max-hands must be at least 1");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    String deckText() {
        String[] rankNames = {"J", "Q", "K", "A", "10"};
        String[] suitNames = {"Diamonds", "Spades", "Clubs"};
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < ranks; i++) r.append(i > 0 ? " " : "").append(rankNames[i]);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < suits; i++) s.append(i > 0 ? ", " : "").append(suitNames[i]);
        return (ranks * suits) + " cards (" + r + " in " + s + ")";
    }

    String anteText() {
        if (anteEvery <= 0) return ante + " (constant)";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ANTE_LEVELS.length; i++) sb.append(i > 0 ? ", " : "").append(ANTE_LEVELS[i] * ante);
        return sb + " (goes up every " + anteEvery + " hands)";
    }
}
