package objects;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class Deck {
    private final List<Card> cards;

    // adds all the cards to a deck, easy to scale if we change suits/number of cards
    public Deck(int numRanks, int numSuits) {
        Rank[] ranks = Rank.values();
        Suit[] suits = Suit.values();
        if (numRanks < 1 || numRanks > ranks.length || numSuits < 1 || numSuits > suits.length) {
            throw new IllegalArgumentException("Invalid deck size");
        }
        cards = new ArrayList<>();
        // CHANGED (GUI merge): the loops went over ALL suits and ranks, so numRanks/numSuits were
        // ignored and the deck always had 12 cards (J,Q,K,A x 3 suits). Now only the first
        // numSuits suits and numRanks ranks are used, so Deck(3, 2) is the standard 6-card Leduc deck.
        for (int s = 0; s < numSuits; s++) {
            for (int r = 0; r < numRanks; r++) {
                cards.add(new Card(ranks[r], suits[s]));
            }
        }
    }
     // basic actions for deck
    public void  shuffle() {
        Collections.shuffle(cards);
    }

    // CHANGED (testing env): added. Shuffling with a given Random makes the cards reproducible:
    // the bot tester deals exactly the same cards to every bot it compares.
    public void shuffle(Random random) {
        Collections.shuffle(cards, random);
    }

    // CHANGED (testing env): added, used by GameState.viewFor() to build the deck of unseen cards
    public boolean remove(Card card) {
        return cards.remove(card);
    }

    public Card deal() {
        if (cards.isEmpty()) {
            throw new IllegalStateException("Cannot deal from an empty deck.");
        }
        return cards.remove(cards.size() - 1);
    }

    public int remaining() {
        return cards.size();
    }
}
