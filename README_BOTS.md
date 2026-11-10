# Bots: how to add one and how to test it

The bot tester plays thousands of games **without the GUI** and prints the results in the terminal.
Your bot plays against a **human reference** (`humanlike`), a bot that plays like an average human
player, so you don't need a person to play 1000 games.

```
src/main/java/
├── bots/
│   ├── BotRegistry.java      <- the list of bots: ADD YOUR BOT HERE (one line)
│   └── HumanLikeAgent.java   the human reference
├── testing/
│   └── BotTester.java        the testing environment (run this)
└── game/
    ├── PlayerAgent.java      the interface every bot implements
    └── HandObserver.java     optional: get told how each hand ended (for learning bots)
```

## 1. Add a bot

**a. Write the class** (in `src/main/java/bots/`, or wherever you like):

```java
package bots;

import java.util.List;
import game.PlayerAgent;
import objects.*;

public class MyAgent implements PlayerAgent {

    public MyAgent() { }    // a constructor without parameters is required

    @Override
    public Action chooseAction(GameState view, List<Action> legalActions) {
        Player me = view.getCurrentPlayer();                 // you
        Card myCard = me.getHand().getCards().get(0);        // your private card
        Card board = view.getCommunityCard();                // null in round 1
        // ... decide ...
        return legalActions.get(0);                          // must be one of legalActions
    }
}
```

**b. Register it** in `bots/BotRegistry.java`, inside the static block:

```java
register("mybot", MyAgent::new);
```

That's it. The bot can now be tested (`--bots mybot`). The GUI's engine knows it too: `new human mybot`.

### What your bot can see (`view`)
`view` is **a copy of the table, as you would see it sitting there**. You can't see the other players' cards,
except at the showdown, where they are shown. You can't change the real game through it.

| You want | Use |
|---|---|
| your card | `view.getCurrentPlayer().getHand().getCards().get(0)` |
| the community card | `view.getCommunityCard()` (`null` in round 1) |
| the round | `view.getRound()`: `PRETURN` (round 1), `POSTTURN` (round 2) |
| chips, bets, who folded | `view.getPlayers()`: `getChips()`, `getCurrentBet()` (this hand), `isFolded()` |
| amount to call | highest `getCurrentBet()` of the players still in, minus yours |
| raise size | 2 × ante in round 1, 4 × ante in round 2 (`view.getAnte()`); at most 2 raises per round (`view.getRaisesThisRound()`) |
| the pot | `view.getPotTotal()` |
| the deck options | `view.getNumRanks()` (3 = J Q K, 4 = + A, 5 = + 10), `view.getNumSuits()` |
| the cards you haven't seen | `view.getDeck()`: shuffled, safe to `deal()` from to simulate (MCTS) |
| your seat | `view.getCurrentPlayerIndex()` |

`legalActions` is the list of allowed moves (`FOLD`, `CHECK`, `CALL`, `RAISE`). The tester counts an illegal
move or an exception, reports it, and replaces it by check/fold, so the test keeps running.

### Learning bots
The project manual asks for an agent that adapts or learns. If your bot also implements `game.HandObserver`,
it is told after every hand how it ended:

```java
public class MyAgent implements PlayerAgent, HandObserver {
    @Override
    public void handFinished(GameState view, int mySeat) {
        // view.getPlayers(): chips after the payout, getCurrentBet() = what each put in this hand,
        // the cards of everyone who reached the showdown, view.getRound() == SHOWDOWN if cards were compared
    }
}
```
By default the tester keeps **the same bot object for all games**, so what it learns carries over.
Use `--fresh-bots` to start from scratch every game.

## 2. Test it

Build and run (Windows: `test-bots.bat`, Mac/Linux: `./test-bots.sh`; both build first):

```
test-bots.bat                                   every registered bot, "standard" test
test-bots.bat --bots mybot                      only your bot
test-bots.bat --bots mybot,otherbot,random      compare several bots (same cards for all)
test-bots.bat --bots mybot --preset 3players    another preset
test-bots.bat --bots mybot --chips 50 --games 500     your own parameters (they change the preset)
test-bots.bat --suite                           every preset + a summary table
test-bots.bat --help                            all options
```

Without the scripts, after building: `java -cp godot/engine/leduc-holdem.jar testing.BotTester --bots mybot`.
In **VS Code**: Run and Debug → "Bot tester: standard" / "Bot tester: all presets" (`.vscode/launch.json`).
To test your own bot there, add `--bots mybot` to the `args` of that configuration.

| Option | Meaning | Values |
|---|---|---|
| `--bots a,b` | bots to test | names from `BotRegistry`, or a full class name (`bots.MyAgent`) |
| `--opponent` | who they play against | default `humanlike` (also: `random`, any bot) |
| `--preset` | a recommended test (below) | `standard` (default), `short`, `3players`, `4players`, `bigdeck`, `tournament` |
| `--suite` | run all presets | |
| `--players` | number of players | 2–4 (your bot + the rest are opponents) |
| `--ranks` / `--suits` | number of cards | ranks 3–5 (J Q K, + A, + 10), suits 2–3 (Diamonds, Spades, + Clubs) |
| `--chips` | starting chips | |
| `--ante` | starting ante | raises are 2 × ante, then 4 × ante |
| `--ante-every` | the ante goes up (×1, 2, 3, 5, 10, 20) every N hands | 0 = never |
| `--games` | games per bot | rounded up to a multiple of the players |
| `--max-hands` | a game stops after this many hands (most chips wins) | default 1000 |
| `--seed` | other seed = other cards | default 42 |

## 3. Read the results

```
RESULTS (a fair share of the wins is 50.0%; antes/100 = chips won per 100 hands, divided by the ante)
Bot                 Games   Wins  Draws   Win %    95% interval        Antes/100   Hands/g  Stopped
random               2000     31      0    1.6%    1.1 -   2.2%    -93.4 +-  2.7      20.7        0
humanlike            2000    999      0   50.0%   47.8 -  52.1%     -0.1 +-  2.8      30.4        0
mybot                2000   1551      0   77.6%   75.7 -  79.3%    +32.0 +-  2.4      34.4        0
```

- **Win % and 95% interval**: share of the games won. If the whole interval is above the fair share
  (50% with 2 players, 33.3% with 3, 25% with 4), your bot is better than the opponent, with 95% certainty.
  The **VERDICT** section says this in words.
- **Antes/100**: chips won per 100 hands, divided by the ante. It's like "big blinds per 100 hands", the
  usual measure in poker research. It's **the most precise way to compare bots**. Use it when several bots
  all win almost every game. The **RANKING** section sorts by it.
- **Hands/g**: average hands per game. **Stopped**: games that reached `--max-hands` and were decided by chips.
- **PLAYING STYLE**: how the bot plays. AF = raises / calls. Fold/bet = how often it folds when facing a bet.
  Bluff = how often it raises with a weak hand when nobody has bet. VPIP = hands where it called or raised.
  Showdown = hands that reached the showdown. Won SD = showdowns where it won chips (a split pot isn't counted).
  ms/move = thinking time, which matters for MCTS. The opponents' style is shown too, for comparison.
- **WARNING** lines: your bot made illegal moves or threw exceptions. Fix those first.

## 4. The recommended parameters (presets), and why

| Preset | Players | Cards | Chips | Ante | Why |
|---|---|---|---|---|---|
| **standard** (main test) | 2 | 6 (J Q K × 2) | 100 | 1, constant | The official Leduc Hold'em of the research papers [8, 9], so results can be compared with published work. 100 chips = 100 antes, and a hand costs at most 13 chips, so the stack almost never limits the betting: it measures **decisions, not luck of survival**. A constant ante removes the extra luck of rising antes. |
| short | 2 | 6 | 20 | 1 | The GUI's default game: short stacks, all-ins matter. |
| 3players / 4players | 3 / 4 | 6 | 100 | 1 | The GUI allows up to 4 players; multi-way play is different (fewer bluffs, more hands at the showdown). |
| bigdeck | 2 | 15 (10 J Q K A × 3) | 100 | 1 | The biggest deck of the menu: does the bot handle other deck sizes? |
| tournament | 3 | 6 | 50 | rising every 10 hands | Increasing pressure, like a tournament. |

**Number of games: 2000 per preset (the default).** The 95% interval of the win rate is about
±1.96 × √(0.25 / games):

| Games | 500 | 1000 | **2000** | 5000 |
|---|---|---|---|---|
| Win % precision | ±4.4 | ±3.1 | **±2.2** | ±1.4 |

With 2000 games the standard test plays more than a million hands. Antes/100 is then precise to about ±1,
which is enough to see small differences between bots. It takes a few seconds per bot, and `--suite` about
a minute for two bots (more for slow bots such as MCTS; see the ms/move column).

**Fairness: "duplicate" games**, the method of the Annual Computer Poker Competition [10, 11]. Every deal
is played once from each seat: with 2 players your bot gets the good cards in one game and the
opponent's cards in the next. Because the deals depend only on the seed, **every bot gets exactly the same
cards**, so luck cancels out when you compare bots.

**Advice:** develop with `standard` (fast, precise). Before choosing the final bot, run `--suite` with all
candidates and compare the summary table. The opponent's AF and Fold/bet tell you what you're exploiting.

## 5. The human reference (`humanlike`): how it was made

There is no study of humans playing Leduc Hold'em itself (the only Leduc behaviour study we found is about
bots [12]). So `HumanLikeAgent` follows what studies found about how **average people** play poker in
general and in simplified poker games:

| Finding | Source | In the bot |
|---|---|---|
| People **bluff too little** and **call too often** compared with optimal play, in a simplified poker game | Rapoport, Erev, Abraham & Olson (1997) [1] | rarely raises with weak cards (7% bluffs); folds only ~30% of the time when facing a bet |
| Novices **call too often** and play further from optimal than experienced players; people vary a lot and don't follow the "cutoff" strategies of the theory | Van Essen & Wooders (2015) [2]; Seale & Phelan (2010) [3] | random choices with fixed probabilities, not exact calculations |
| Low-stakes players are mostly **passive**: they play many hands but call instead of raising; aggressive (tight-aggressive) play earns the most | Siler (2010) [4]; player-tracking statistics: average low-stakes VPIP 28–35%, PFR 12–18%, aggression factor ≈ 1.5 or less for "loose-passive" players (good players 2–3.5) [5] | AF ≈ 1.0–1.8 depending on the table |
| After **losing a big pot**, players play looser and more aggressively (tracked over the next 12 hands) | Smith, Levere & Kurtzman (2009) [6] | "tilt": after losing ≥ 1/3 of its chips (or ≥ 10 antes) in a hand, folds half as often and raises 50% more for 12 hands |
| Tilt after big losses is common, even for experienced players | Palomäki, Laakasuo & Salmela (2013) [7] | same |

How it decides (`HumanLikeAgent.java`): like a person, it doesn't compute exact odds. It puts its hand in
a category: MONSTER (pair with the community card), STRONG (one of the highest cards in round 1), MEDIUM, WEAK.
It then picks an action at random from a probability table. It also bluffs less against several opponents and
folds more when a call would cost most of its chips.

**Check against the optimal strategy.** The studies describe humans relative to optimal play, so we computed
the optimal (equilibrium) strategy of standard Leduc with CFR+. It gives an expected −0.082 antes per hand for
the first player, close to the commonly reported value of about −0.086. Then we compared:

| | humanlike | optimal (equilibrium) | research says humans... |
|---|---|---|---|
| folds when facing a bet | 30% | 42% | call too often ✔ |
| bluffs (raise with a weak hand, unbet) | 7% | 13.5% | bluff too little ✔ |
| AF (raises / calls) | 1.6 | 2.5 | are passive ✔ |

Checks of the testing environment itself:
- `humanlike` against copies of itself wins its fair share in every preset (e.g. 51.3% with 2 players,
  34.6% with 3, 25.7% with 4; always within the 95% interval). So the test isn't biased toward any seat.
  The numbers change a little between runs: the cards are fixed by the seed, but the bots' random choices aren't.
- A simple tight-aggressive rule bot beats it clearly (+36 antes/100), the way disciplined players beat
  average ones. `random` (the manual's baseline) loses almost every game.

Limits, to be honest about: the probabilities are our translation of these findings into Leduc. They are
not fitted to recorded human Leduc games, because none exist. Some sources [5] are poker-training sites, not
peer-reviewed. For [1]–[4], [6] and [7] we could read the abstracts and summaries but not the full papers.
Real humans also differ more from each other than one bot can [2].

### Sources
1. Rapoport, A., Erev, I., Abraham, E. V., & Olson, D. E. (1997). Randomization and adaptive learning in a simplified poker game. *Organizational Behavior and Human Decision Processes*, 69(1), 31–49. https://ideas.repec.org/a/eee/jobhdp/v69y1997i1p31-49.html
2. Van Essen, M., & Wooders, J. (2015). Blind stealing: Experience and expertise in a mixed-strategy poker experiment. *Games and Economic Behavior*, 91, 186–206. https://econpapers.repec.org/RePEc:eee:gamebe:v:91:y:2015:i:c:p:186-206 (working paper: https://ideas.repec.org/p/uts/ecowps/6.html)
3. Seale, D. A., & Phelan, S. E. (2010). Bluffing and betting behavior in a simplified poker game. *Journal of Behavioral Decision Making*, 23(4), 335–352. https://scinapse.io/papers/2052103201
4. Siler, K. (2010). Social and psychological challenges of poker. *Journal of Gambling Studies*, 26, 401–420. https://doi.org/10.1007/s10899-009-9168-2
5. Player-tracking statistics (non-academic): https://www.deucescracked.com/poker/strategy/hud-stats, https://www.vip-grinders.com/poker-strategy/what-is-a-fish-in-poker/, https://www.pokertraining.com/poker/poker_statistics.php
6. Smith, G., Levere, M., & Kurtzman, R. (2009). Poker player behavior after big wins and big losses. *Management Science*, 55(9), 1547–1555. https://doi.org/10.1287/mnsc.1090.1044
7. Palomäki, J., Laakasuo, M., & Salmela, M. (2013). "This is just so unfair!": A qualitative analysis of loss-induced emotions and tilting in on-line poker. *International Gambling Studies*, 13(2), 255–270. https://ideas.repec.org/a/taf/intgms/v13y2013i2p255-270.html
8. Southey, F., et al. (2005). Bayes' Bluff: Opponent modelling in poker. *UAI 2005* (introduces Leduc Hold'em). https://arxiv.org/abs/1207.1411
9. Leduc Hold'em rules (6 cards, 2 rounds, bets 2 then 4, max 2 raises per round): https://github.com/VinQbator/leduc, https://pettingzoo.farama.org/environments/classic/leduc_holdem/
10. Zinkevich, M., & Littman, M. (2006). The 2006 AAAI Computer Poker Competition (duplicate matches). https://www.martin.zinkevich.org/publications/competition.pdf
11. Davidson, J., Archibald, C., & Bowling, M. (2013). Baseline: practical control variates for agent evaluation in zero-sum domains. *AAMAS 2013*. https://www.cs.ualberta.ca/~games/poker/publications/AAMAS13-baseline.pdf
12. Začiragić, T., Plaat, A., & Batenburg, K. J. (2025). Analysis of bluffing by DQN and CFR in Leduc Hold'em poker. https://arxiv.org/abs/2509.04125
