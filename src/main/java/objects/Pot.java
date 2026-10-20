package objects;

import java.util.HashSet;
import java.util.Set;

public class Pot {
    private int amount;
    private final Set<Player> players;

    public Pot() {
        amount = 0;
        players = new HashSet<>();
    }

    public void addChips(int contributionAmount, Player contributor) {
        amount += contributionAmount;
        players.add(contributor);
    }

    // CHANGED (GUI merge): added. The pot was never emptied, so after a few hands it held the chips
    // of every hand played so far. GameState.resetForNewHand() now calls this.
    public void reset() {
        amount = 0;
        players.clear();
    }

    // CHANGED (GUI merge): added getters, the pot's content couldn't be read before
    public int getAmount() {
        return amount;
    }

    public Set<Player> getPlayers() {
        return Set.copyOf(players);
    }
}
