package bots;

import game.LeducRules;
import game.PlayerAgent;
import objects.Action;
import objects.Card;
import objects.GameState;
import objects.Player;
import objects.Rank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Single-observer Information Set Monte Carlo Tree Search (SO-ISMCTS).
 *
 * On every decision the agent does this:
 *   repeat "x iterations" times:
 *     1. DETERMINIZE:    guess the hidden cards (a "possible world" that fits what I can see)
 *     2. SELECT + EXPAND: walk down the tree, then add ONE new node
 *     3. ROLLOUT:         play random legal moves until the hand ends
 *     4. BACKPROPAGATE:   push the result back up the path
 *   then play the root action that was visited the most.
 *
 * "Information set" = all the worlds that look identical from my point of view.
 * Each guess in step 1 is one world from that set, and the tree collects what works across many of them.
 */
public class IsmctsAgent implements PlayerAgent {

    // settings
    // how many simulated hands per decision. More = more precise but slower.
    private final int iterations;

    // how much the agent prefers untried actions over actions that already look good (UCB below).
    // Payoffs are scaled to roughly [-1, 1], so 0.5 to 1.5 is a sensible range to test.
    private final double explorationC;

    // random source for guessing cards and for random moves
    private final Random rng = new Random();

    // no-argument constructor, required by the bot tester
    public IsmctsAgent() {
        this(500);
    }

    public IsmctsAgent(int iterations) {
        this(iterations, 1.0);
    }

    public IsmctsAgent(int iterations, double explorationC) {
        this.iterations = iterations;
        this.explorationC = explorationC;
    }

    // tree
    private static class Node {
        // children[a.ordinal()] = node reached by playing action a. null = never tried.
        Node[] children = new Node[Action.values().length];

        // how many simulations passed through this node
        int visits = 0;

        // sum of the final payoffs of the player who made the move INTO this node.
        // average reward = totalReward / visits. Storing it per mover is what makes
        // the algorithm work with 3 or 4 players (there is no simple "my gain = your loss").
        double totalReward = 0;
    }

    // main entry point

    /**
     * Called by the game when it is this agent's turn.
     * 'state' is the copy of the table made by GameState.viewFor(): it contains the agent's card but
     * not the opponents' cards, so it can't cheat by accident.
     */
    @Override
    public Action chooseAction(GameState state, List<Action> legalActions) {
        // nothing to think about if there is only one legal move
        if (legalActions.size() == 1) return legalActions.get(0);

        int me = state.getCurrentPlayerIndex();   // my seat
        Node root = new Node();                   // a fresh tree for every decision

        for (int i = 0; i < iterations; i++) {
            // 1. DETERMINIZATION: every iteration gets a NEW guess of the hidden cards
            Sim sim = new Sim(state, me, rng);
            runIteration(root, sim);
        }

        // Pick the most visited root action (more stable than the highest average:
        // a rarely tried action can have a lucky average). Only actions the real game allows.
        Action best = null;
        int bestVisits = -1;
        for (Action a : legalActions) {
            Node child = root.children[a.ordinal()];
            if (child != null && child.visits > bestVisits) {
                bestVisits = child.visits;
                best = a;
            }
        }
        if (best != null) return best;

        // fallback (should not happen, but just in case): the safest legal move
        return legalActions.contains(Action.CHECK) ? Action.CHECK : legalActions.get(0);
    }

    // one MCTS iteration

    private void runIteration(Node root, Sim sim) {
        List<Node> path = new ArrayList<>();     // nodes visited in this iteration
        List<Integer> actors = new ArrayList<>(); // who made the move into each of those nodes
        Node node = root;
        root.visits++;                           // UCB needs the parent's visit count

        // 2. SELECTION + EXPANSION
        // Walk down the tree. At each step: if some legal action was never tried from this node,
        // try one (this adds a new node, and we stop). Otherwise follow the action UCB likes best.
        while (!sim.terminal) {
            int actor = sim.current;
            Action[] legal = sim.legalActions();

            List<Action> untried = new ArrayList<>();
            for (Action a : legal) {
                if (node.children[a.ordinal()] == null) untried.add(a);
            }

            Action chosen;
            boolean expanded = false;
            if (!untried.isEmpty()) {
                chosen = untried.get(rng.nextInt(untried.size()));
                node.children[chosen.ordinal()] = new Node();   // expansion: one new node
                expanded = true;
            } else {
                chosen = bestByUcb(node, legal);                // selection
            }

            sim.apply(chosen);                  // the simulated hand advances in step with the tree
            node = node.children[chosen.ordinal()];
            path.add(node);
            actors.add(actor);

            if (expanded) break;                // only ONE new node per iteration
        }

        // 3. ROLLOUT
        // From where the tree ends, play uniformly random legal moves until the hand is over.
        // Basic and not optimal (random play is bad in poker) but gives a rough value for the new position.
        while (!sim.terminal) {
            Action[] legal = sim.legalActions();
            sim.apply(legal[rng.nextInt(legal.length)]);
        }

        // 4. BACKPROPAGATION
        // Each node on the path is credited with the final payoff of the player who moved into it.
        for (int i = 0; i < path.size(); i++) {
            Node n = path.get(i);
            n.visits++;
            n.totalReward += sim.payoffs[actors.get(i)];
        }
    }

    /**
     * UCB1 (Upper Confidence Bound):  score = averageReward + C * sqrt( ln(parentVisits) / childVisits )
     *  - first term  = EXPLOITATION: actions that did well so far
     *  - second term = EXPLORATION:  grows for actions that were rarely tried, so none is ignored forever
     */
    private Action bestByUcb(Node node, Action[] legal) {
        Action best = legal[0];
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Action a : legal) {
            Node child = node.children[a.ordinal()];
            double score = child.totalReward / child.visits
                    + explorationC * Math.sqrt(Math.log(node.visits) / child.visits);
            if (score > bestScore) {
                bestScore = score;
                best = a;
            }
        }
        return best;
    }

    // simulation

    /**
     * A small, fast copy of ONE hand, built from the real (viewed) GameState, with the hidden
     * cards guessed. It copies the logic of LeducRules and GameFlow so the search can play
     * thousands of hands without touching the real game.
     *
     * Cards are stored as numbers: id = suitIndex * numRanks + rankIndex.
     */
    private static class Sim {

        // KEEP THESE EQUAL to the raise multipliers in LeducRules (they are private there)
        static final int RAISE_PRETURN = 2, RAISE_POSTTURN = 4;

        final int n;                // number of players
        final int ante;
        final int numRanks;
        final int first;            // seat that starts every betting round
        final int[] chips;          // chips left per player
        final int[] bet;            // chips each player put in this hand
        final int[] hole;           // each player's card id (-1 = folded, card irrelevant)
        final int[] rankValue;      // rank index -> strength value (J=11 ... A=14, TEN=10)
        final boolean[] folded;
        final double scale;         // payoffs are divided by this so they are small numbers

        int community;              // community card id
        int current;                // seat whose turn it is
        int actions;                // actions taken in this betting round (like GameState)
        int raises;                 // raises in this betting round (capped by the rules)
        boolean postflop;           // false = round 1, true = round 2
        boolean terminal;           // true when the hand is over
        double[] payoffs;           // filled at the end: (won - invested) / scale per player

        // Copies the public state and DETERMINIZES (guesses every card the agent cannot see).
        Sim(GameState gs, int me, Random rng) {
            List<Player> players = gs.getPlayers();
            n = players.size();
            ante = gs.getAnte();
            numRanks = gs.getNumRanks();
            first = gs.getFirstPlayerIndex();

            rankValue = new int[numRanks];
            for (int r = 0; r < numRanks; r++) rankValue[r] = Rank.values()[r].getValue();

            // copy the public information
            chips = new int[n];
            bet = new int[n];
            hole = new int[n];
            folded = new boolean[n];
            for (int i = 0; i < n; i++) {
                chips[i] = players.get(i).getChips();
                bet[i] = players.get(i).getCurrentBet();
                folded[i] = players.get(i).isFolded();
            }

            // the only cards it can see: its own, and the community card if it is out
            int myCard = id(players.get(me).getHand().getCards().get(0));
            Card comm = gs.getCommunityCard();
            int commCard = (comm == null) ? -1 : id(comm);

            // every card it can NOT see goes into 'unseen'; shuffle it and hand it out
            List<Integer> unseen = new ArrayList<>();
            for (int c = 0; c < numRanks * gs.getNumSuits(); c++) {
                if (c != myCard && c != commCard) unseen.add(c);
            }
            Collections.shuffle(unseen, rng);

            int next = 0;
            for (int i = 0; i < n; i++) {
                if (i == me) hole[i] = myCard;               // its own card is known
                else if (folded[i]) hole[i] = -1;            // folded players' cards never matter
                else hole[i] = unseen.get(next++);           // guess for an active opponent
            }
            // if the community card is not out yet, guess it too
            community = (commCard >= 0) ? commCard : unseen.get(next);

            postflop = gs.getRound() == GameState.Round.POSTTURN;
            current = gs.getCurrentPlayerIndex();
            actions = gs.getActionsThisRound();
            raises = gs.getRaisesThisRound();

            // biggest possible loss in one hand: ante + the maximum number of raises in both rounds
            scale = ante + LeducRules.MAX_RAISES_PER_ROUND * (RAISE_PRETURN + RAISE_POSTTURN) * ante;
        }

        private int id(Card c) {
            return c.getSuit().ordinal() * numRanks + c.getRank().ordinal();
        }

        private int raiseAmount() {
            return (postflop ? RAISE_POSTTURN : RAISE_PRETURN) * ante;
        }

        // Same logic as LeducRules.getLegalActions.
        Action[] legalActions() {
            if (chips[current] == 0) return new Action[]{Action.CHECK};   // all-in: nothing to decide
            int toCall = highestBet() - bet[current];
            boolean canRaise = raises < LeducRules.MAX_RAISES_PER_ROUND
                    && chips[current] >= toCall + raiseAmount();
            if (toCall == 0) {
                // difference from the real rules: FOLD is left out when checking is free,
                // because folding then is never useful (it only shrinks the search)
                return canRaise ? new Action[]{Action.CHECK, Action.RAISE}
                        : new Action[]{Action.CHECK};
            }
            return canRaise ? new Action[]{Action.FOLD, Action.CALL, Action.RAISE}
                    : new Action[]{Action.FOLD, Action.CALL};
        }

        // Same logic as LeducRules.applyAction + the round handling of GameFlow.
        void apply(Action a) {
            int toCall = highestBet() - bet[current];
            switch (a) {
                case FOLD:
                    folded[current] = true;      // a fold does not count as an action
                    break;
                case CHECK:
                    actions++;
                    break;
                case CALL:
                    pay(current, Math.min(toCall, chips[current]));   // all-in if short of chips
                    actions++;
                    break;
                case RAISE:
                    pay(current, toCall + raiseAmount());
                    raises++;
                    actions = 1;                 // the raiser's own action; everyone else must react
                    break;
            }

            // pass the turn to the next player who has not folded
            if (activeCount() > 1) {
                do {
                    current = (current + 1) % n;
                } while (folded[current]);
            }

            if (activeCount() == 1) {
                endByFold();
            } else if (bettingRoundOver()) {
                if (!postflop) {
                    // round 1 over: the community card is turned, round 2 starts with the first player
                    postflop = true;
                    actions = 0;
                    raises = 0;
                    current = first;
                    while (folded[current]) current = (current + 1) % n;
                } else {
                    endByShowdown();
                }
            }
        }

        private void pay(int p, int amount) {
            chips[p] -= amount;
            bet[p] += amount;
        }

        private int highestBet() {
            int h = 0;
            for (int i = 0; i < n; i++) if (!folded[i]) h = Math.max(h, bet[i]);
            return h;
        }

        private int activeCount() {
            int c = 0;
            for (int i = 0; i < n; i++) if (!folded[i]) c++;
            return c;
        }

        // Round is over when everyone active has acted and all non-all-in players have matched the bet.
        private boolean bettingRoundOver() {
            if (actions < activeCount()) return false;
            int h = highestBet();
            for (int i = 0; i < n; i++) {
                if (folded[i] || chips[i] == 0) continue;   // all-in players need not match
                if (bet[i] != h) return false;
            }
            return true;
        }

        //Hand strength: a pair with the community card beats any high card.
        private int strength(int p) {
            int rank = hole[p] % numRanks;
            return (rank == community % numRanks) ? 1000 + rankValue[rank] : rankValue[rank];
        }

        //Everyone else folded: the last player takes the whole pot.
        private void endByFold() {
            int pot = 0, winner = -1;
            for (int i = 0; i < n; i++) {
                pot += bet[i];
                if (!folded[i]) winner = i;
            }
            payoffs = new double[n];
            for (int i = 0; i < n; i++) payoffs[i] = -bet[i] / scale;   // everyone loses what they put in
            payoffs[winner] += pot / scale;                             // the winner gets the pot
            terminal = true;
        }

        //Showdown: best hand(s) split the whole pot (simplification: no side pots, so all-in situations are slightly off).
        private void endByShowdown() {
            int pot = 0, best = -1, winners = 0;
            for (int i = 0; i < n; i++) {
                pot += bet[i];
                if (folded[i]) continue;
                int s = strength(i);
                if (s > best) { best = s; winners = 0; }
                if (s == best) winners++;
            }
            payoffs = new double[n];
            for (int i = 0; i < n; i++) {
                double won = (!folded[i] && strength(i) == best) ? pot / (double) winners : 0;
                payoffs[i] = (won - bet[i]) / scale;      // net result, normalized
            }
            terminal = true;
        }
    }
}