package objects;

/**
 * I think we are working with 2 suits, but can be easily changeable
 */
public enum Suit {
    // CHANGED (GUI merge): HEARTS -> DIAMONDS, to match the card designs (Diamond, Spade, Club).
    // The deck uses the first numSuits suits: 2 = Diamonds + Spades, 3 = + Clubs.
    DIAMONDS, SPADES, CLUBS
}
