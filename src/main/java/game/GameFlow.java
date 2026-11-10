package game;

import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public class GameFlow {

    private final GameState state;
    private final Rules rules;
    private final PlayerAgent[] agents;
    private final AnteSchedule anteSchedule;
    private int handsPlayed;

        public GameFlow(GameState state, Rules rules, PlayerAgent[] agents) {
        this(state, rules, agents, AnteSchedule.constant(1));
    }
    
    public GameFlow(GameState state, Rules rules, PlayerAgent[] agents, AnteSchedule anteSchedule) {
        if (agents.length != state.getPlayers().size()) {
            throw new IllegalArgumentException("Need exactly one agent per player.");
        }
        this.state = state;
        this.rules = rules;
        this.agents = agents;
        this.anteSchedule = anteSchedule;
        this.handsPlayed = 0;
    }

    // plays a single hand: deal -> bet -> reveal -> bet -> showdown -> payout
    public void playHand() {
        handsPlayed++;
        state.setAnte(anteSchedule.getAnte(handsPlayed));

        state.resetForNewHand();
        for (Player p : state.getPlayers()) {
            if (p.getChips() < state.getAnte()) p.fold();
        }
        state.skipFoldedPlayers();
        System.out.println("Ante: " + state.getAnte() + ", first to act: " + state.getCurrentPlayer().getName());

        collectAntes();
        dealHoleCards();

        runBettingRound();

        if (!state.onlyOnePlayerLeft()) {
            state.setCommunityCard(state.getDeck().deal());
            state.setRound(GameState.Round.POSTTURN);
            state.resetActionsThisRound();
            state.startRoundFromFirstPlayer(); // CHANGED (GUI merge): round 2 starts with the first player again
            runBettingRound();
        }

        resolveShowdownAndPayout();
        notifyObservers(); // CHANGED (testing env): see HandObserver
        state.rotateFirstPlayer();
    }

    public void playHands(int count) {
        for (int i = 0; i < count; i++) {
            if (playersWhoCanPlay() < 2) {
                System.out.println("Not enough players with chips left. Game over");
                return;
            }
            System.out.println("Hand " + (handsPlayed + 1));
            playHand();
            System.out.println();
        }
    }

    private int playersWhoCanPlay() {
        int nextAnte = anteSchedule.getAnte(handsPlayed + 1);
        int n = 0;
        for (Player p : state.getPlayers()) {
            if (p.getChips() >= nextAnte) n++;
        }
        return n;
    }

    // CHANGED (testing env): added. Bots that implement HandObserver are told how the hand ended
    // (chips won or lost, cards shown at the showdown), e.g. to learn about their opponents.
    private void notifyObservers() {
        for (int i = 0; i < agents.length; i++) {
            if (agents[i] instanceof HandObserver observer) {
                observer.handFinished(state.viewFor(i), i);
            }
        }
    }

    // the steps

    private void collectAntes() {
        for (Player p : state.getPlayers()) {
            if (p.isFolded()) continue;
            p.bet(state.getAnte());
            state.addToPot(p, state.getAnte());
        }
    }

    private void dealHoleCards() {
        for (Player p : state.getPlayers()) {
            if (p.isFolded()) continue;
            p.getHand().addCard(state.getDeck().deal());
        }
    }

    private void runBettingRound() {
        while (!rules.isBettingRoundOver(state) && !state.onlyOnePlayerLeft()) {
            Player current = state.getCurrentPlayer();
            PlayerAgent agent = agents[state.getCurrentPlayerIndex()];

            List<Action> legalActions = rules.getLegalActions(state);
            // CHANGED (testing env): the bot gets a copy of the table with only what it may see
            // (its own card, not the others'), instead of the real GameState. See GameState.viewFor().
            Action chosen = agent.chooseAction(state.viewFor(state.getCurrentPlayerIndex()), legalActions);

            System.out.println(current.getName() + " -> " + chosen);
            rules.applyAction(state, chosen);
        }
    }

    private void resolveShowdownAndPayout() {
        Player winner;
        if (state.onlyOnePlayerLeft()) {
            winner = state.getLastPlayerStanding();
            System.out.println(winner.getName() + " wins (opponent folded), pot = " + state.getPotTotal());
        } else {
            state.setRound(GameState.Round.SHOWDOWN);
            Card community = state.getCommunityCard();
            System.out.println("Community card: " + community);
            for (Player p : state.getPlayers()) {
                if (p.isFolded()) continue; // use if (p.getHands().getCards().isEmpty()) continue; for debugging since folded cards will be visible then
                System.out.println(p.getName() + " had " + p.getHand().getCards());
            }
            // CHANGED (GUI merge): was "winner = rules.determineWinner(state)" + winner takes the whole pot.
            // That gave the whole pot to one player on a tie, and gave an all-in player chips they never
            // matched. payShowdown() splits ties and pays side pots.
            payShowdown();
            return;
        }
        winner.addChips(state.getPotTotal());
    }

    // CHANGED (GUI merge): added.
    // The pot is paid in layers ("side pots"): every layer goes to the best hand among the players who
    // put at least that much in. A player who went all-in for 3 chips can only win 3 chips from each
    // opponent. Equal hands share a layer (an odd chip goes to the first winner).
    // Without any all-in this is simply: the best hand takes the whole pot, ties split it.
    private void payShowdown() {
        List<Player> players = state.getPlayers();
        TreeSet<Integer> levels = new TreeSet<>();
        for (Player p : players) {
            if (p.getCurrentBet() > 0) levels.add(p.getCurrentBet());
        }
        Map<Player, Integer> winnings = new LinkedHashMap<>();
        int previous = 0;
        for (int level : levels) {
            int layer = 0;
            List<Player> contenders = new ArrayList<>();
            List<Player> payers = new ArrayList<>();
            for (Player p : players) {
                layer += Math.min(p.getCurrentBet(), level) - Math.min(p.getCurrentBet(), previous);
                if (p.getCurrentBet() >= level) {
                    payers.add(p);
                    if (!p.isFolded()) contenders.add(p);
                }
            }
            // nobody still in the hand reached this level (the only player who did folded later):
            // the chips go back to whoever put them in
            List<Player> winners = contenders.isEmpty() ? payers : rules.determineWinners(state, contenders);
            for (int i = 0; i < winners.size(); i++) {
                int share = layer / winners.size() + (i < layer % winners.size() ? 1 : 0);
                winners.get(i).addChips(share);
                winnings.merge(winners.get(i), share, Integer::sum);
            }
            previous = level;
        }
        winnings.forEach((p, amount) -> System.out.println(p.getName() + " wins " + amount + " at showdown"));
    }
}
