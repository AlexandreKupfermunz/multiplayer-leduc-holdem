package game;

import objects.GameState;

/**
 * Optional, for bots that learn: implement this next to PlayerAgent and GameFlow calls
 * handFinished() after every hand (also the hands you folded or sat out).
 *
 * view: the final table as you are allowed to see it (GameState.viewFor): your own card, the community
 * card if it was revealed, and the cards of every player who reached the showdown.
 * getChips() is after the payout, getCurrentBet() is what each player put in during this hand,
 * getRound() is SHOWDOWN if the hand was decided by comparing cards.
 */
public interface HandObserver {
    void handFinished(GameState view, int mySeat);
}
