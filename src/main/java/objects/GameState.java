package objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Random; 

public class GameState {

    public enum Round {
        PRETURN, 
        POSTTURN, 
        SHOWDOWN
    }

    private final List<Player> players;
    private Deck deck;
    private final Pot pot;
    private final int numRanks;
    private final int numSuits;

    private Card communityCard;
    private int potTotal;
    private int currentPlayerIndex;
    private int firstPlayerIndex;
    private Round round;
    private int actionsThisRound;
    private int ante;
    // CHANGED (GUI merge): added, LeducRules needs it to allow at most 2 raises per betting round
    private int raisesThisRound;
    // CHANGED (testing env): kept, so the deck is shuffled with it (reproducible deals for the bot tester)
    private final Random random;

    public GameState(List<Player> players, int numRanks, int numSuits) {
        this(players, numRanks, numSuits, new Random());
    }

    public GameState(List<Player> players, int numRanks, int numSuits, Random random) {
        this.players = players;
        this.numRanks = numRanks;
        this.numSuits = numSuits;
        this.deck = new Deck(numRanks, numSuits);
        this.pot = new Pot();
        this.firstPlayerIndex = random.nextInt(players.size());
        this.ante = 1;
        this.random = random; // CHANGED (testing env)
    }

    public void resetForNewHand() {
        for (Player p : players) {
            p.resetForNewHand();
        }
        deck = new Deck(numRanks, numSuits);
        deck.shuffle(random); // CHANGED (testing env): was deck.shuffle(), now uses the state's Random
        communityCard = null;
        potTotal = 0;
        pot.reset(); // CHANGED (GUI merge): the Pot object kept the chips of all previous hands
        round = Round.PRETURN;
        currentPlayerIndex = firstPlayerIndex;
        actionsThisRound = 0;
        raisesThisRound = 0; // CHANGED (GUI merge): see raisesThisRound
    }

    // CHANGED (GUI merge): added. The second betting round now starts again with the player who
    // started the hand (standard Leduc), instead of continuing from where round 1 stopped.
    public void startRoundFromFirstPlayer() {
        currentPlayerIndex = firstPlayerIndex;
        skipFoldedPlayers();
    }

    // CHANGED (testing env): added.
    // A COPY of the table as the player in `seat` is allowed to see it. GameFlow gives this to the bots
    // instead of the real GameState, so a bot:
    //  - cannot see the other players' cards (except at the showdown, where they are shown) or the deck order,
    //  - cannot change the real game by accident (e.g. by calling getDeck().deal() or bet()).
    // The copy's deck holds the cards this player has NOT seen, shuffled: a bot can deal from it to
    // simulate possible outcomes (e.g. MCTS) without cheating.
    public GameState viewFor(int seat) {
        List<Player> copies = new ArrayList<>();
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            Player c = new Player(p.getName(), p.getChips() + p.getCurrentBet());
            c.bet(p.getCurrentBet());
            if (p.isFolded()) c.fold();
            boolean visible = i == seat || (round == Round.SHOWDOWN && !p.isFolded());
            if (visible) {
                for (Card card : p.getHand().getCards()) c.getHand().addCard(card);
            }
            copies.add(c);
        }
        GameState view = new GameState(copies, numRanks, numSuits, new Random());
        view.deck = new Deck(numRanks, numSuits);
        for (Player c : copies) {
            for (Card card : c.getHand().getCards()) view.deck.remove(card);
        }
        if (communityCard != null) view.deck.remove(communityCard);
        view.deck.shuffle(view.random);
        for (Player c : copies) {
            if (c.getCurrentBet() > 0) view.pot.addChips(c.getCurrentBet(), c);
        }
        view.communityCard = communityCard;
        view.potTotal = potTotal;
        view.currentPlayerIndex = currentPlayerIndex;
        view.firstPlayerIndex = firstPlayerIndex;
        view.round = round;
        view.actionsThisRound = actionsThisRound;
        view.ante = ante;
        view.raisesThisRound = raisesThisRound;
        return view;
    }

    // CHANGED (testing env): added, bots need to know which cards can be in the deck
    public int getNumRanks() {
        return numRanks;
    }

    public int getNumSuits() {
        return numSuits;
    }

    // CHANGED (GUI merge): added, counts raises so LeducRules can cap them
    public int getRaisesThisRound() {
        return raisesThisRound;
    }

    public void incrementRaisesThisRound() {
        raisesThisRound++;
    }

    // when moving from preturn to postturn -> counter starts over
    public void resetActionsThisRound() {
        actionsThisRound = 0;
    }

    public void incrementActionsThisRound() {
        actionsThisRound++;
    }

    public int getActionsThisRound() {
        return actionsThisRound;
    }

    public void rotateFirstPlayer() {
        firstPlayerIndex = (firstPlayerIndex + 1) % players.size();
    }

        public int getAnte() {
        return ante;
    }

        public void setAnte(int ante) {
        this.ante = ante;
    }

    // pot
    public void addToPot(Player contributor, int amount) {
        pot.addChips(amount, contributor);
        potTotal += amount;
    }

    public int getPotTotal() {
        return potTotal;
    }

    // turning
    public void advanceToNextPlayer() {
        do {
            currentPlayerIndex = (currentPlayerIndex + 1) % players.size();
        } while (getCurrentPlayer().isFolded() && !onlyOnePlayerLeft());
    }

    public Player getCurrentPlayer() {
        return players.get(currentPlayerIndex);
    }

    public int getCurrentPlayerIndex() {
        return currentPlayerIndex;
    }

    // getters
    public List<Player> getPlayers() {
        return players;
    }

    public Deck getDeck() {
        return deck;
    }

    public Card getCommunityCard() {
        return communityCard;
    }

    public Round getRound() {
        return round;
    }

    public Player getLastPlayerStanding() {
        for (Player p : players) {
            if (!p.isFolded()) {
                return p;
            }
        }
        return null;
    }
    //New for ismcts as 1st round sim and 2nd round sim is independent
    public int getFirstPlayerIndex() {
        return firstPlayerIndex;
    }

    // setters
    public void setCommunityCard(Card communityCard) {
        this.communityCard = communityCard;
    }

    public void setRound(Round round) {
        this.round = round;
        raisesThisRound = 0; // CHANGED (GUI merge): every betting round has its own raise limit
    }

    public boolean onlyOnePlayerLeft() {
        int count = 0;
        for (Player p : players) {
            if (!p.isFolded()) {
                count++;
            }
        }
        return count <= 1;
    }

    public void skipFoldedPlayers() {
        while (getCurrentPlayer().isFolded()) {
            currentPlayerIndex = (currentPlayerIndex + 1) % players.size();
        }
    }
}