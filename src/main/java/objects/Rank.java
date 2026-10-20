package objects;

/**
 * Names of cards in a suit and their corresponding value.
 * Not sure if ace should be high or low, but can be easily changed.
 * Includes a value getter for the cards.
 */
public enum Rank {
    // CHANGED (GUI merge): added TEN for the 5-rank deck of the deck setup menu.
    // The deck uses the first numRanks ranks IN THIS ORDER: 3 = J Q K, 4 = + A, 5 = + 10.
    // That's why TEN is last here; which card is stronger only depends on getValue(), not on this order.
    JACK(11), QUEEN(12), KING(13), ACE(14), TEN(10);

    private final int value;

    Rank(int value) {
        this.value = value;
    }

    public int getValue() {
        return value;
    }
}
