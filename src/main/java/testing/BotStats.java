package testing;

/** Everything measured for one bot (or for all the opponents together) during a test run. */
final class BotStats {
    // games
    long games, wins, draws, gamesStoppedAtMaxHands, handsInGames;
    // hands the bot was dealt into; result of each hand in antes
    long hands;
    double sumAntes, sumSquaredAntes;
    double sumChips, sumSquaredChips;
    long voluntaryHands, showdowns, showdownWins;
    // decisions
    long decisions, folds, checks, calls, raises, facedBet, foldedToBet;
    long weakUnopposed, bluffs; // weak hand and nobody bet yet / ... and it raised anyway
    long illegalMoves, errors, nanos;
    String firstError;

    void handResult(double antesWon, int chipsWon, boolean voluntary, boolean showdown, boolean wonShowdown) {
        hands++;
        sumAntes += antesWon;
        sumChips += chipsWon;
        sumSquaredAntes += antesWon * antesWon;
        sumSquaredChips += chipsWon * chipsWon;
        if (voluntary) voluntaryHands++;
        if (showdown) showdowns++;
        if (showdown && wonShowdown) showdownWins++;
    }

    double winRate() {
        return games == 0 ? 0 : (double) wins / games;
    }

    /** 95% confidence interval of the win rate (Wilson score interval). */
    double[] winRateInterval() {
        if (games == 0) return new double[] {0, 0};
        double z = 1.96, n = games, p = winRate();
        double center = (p + z * z / (2 * n)) / (1 + z * z / n);
        double half = z * Math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / (1 + z * z / n);
        return new double[] {Math.max(0, center - half), Math.min(1, center + half)};
    }

    /** Average result per 100 hands, in antes (like "big blinds per 100 hands" in poker research). */
    double antesPer100() {
        return hands == 0 ? 0 : 100 * sumAntes / hands;
    }

    /** Average result per 100 hands, in total amount of chips */
    double chipsPer100() {
        return hands == 0 ? 0 : 100 * sumChips / hands;
    }

    /** Half width of the 95% confidence interval of antesPer100(). */
    double antesPer100Margin() {
        if (hands < 2) return 0;
        double mean = sumAntes / hands;
        double variance = Math.max(0, (sumSquaredAntes - hands * mean * mean) / (hands - 1));
        return 100 * 1.96 * Math.sqrt(variance / hands);
    }

    double chipsPer100Margin() {
        if (hands < 2) return 0;
        double mean = sumChips / hands;
        double variance = Math.max(0, (sumSquaredChips - hands * mean * mean) / (hands - 1));
        return 100 * 1.96 * Math.sqrt(variance / hands);
    }

    double share(long part, long total) {
        return total == 0 ? 0 : 100.0 * part / total;
    }

    /** Aggression factor = raises / calls (average humans ~1.5 or less, good players 2 to 3.5). */
    double aggression() {
        return calls == 0 ? raises : (double) raises / calls;
    }

    double millisPerDecision() {
        return decisions == 0 ? 0 : nanos / 1e6 / decisions;
    }
}
