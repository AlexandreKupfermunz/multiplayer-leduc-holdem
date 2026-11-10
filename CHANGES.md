# Changes made while connecting the team's engine to the Godot GUI

The rules and the game loop are the team's code (`src/main/java/game`, `src/main/java/objects`).
Every change inside those files is marked in the code with a `// CHANGED (GUI merge): ...` comment
explaining why. Files not listed here are unchanged (`Action`, `Card`, `Hand`, `Player`,
`AnteSchedule`, `PlayerAgent`, `RandomAgent`).

The console version still works: run `game.Main` as before.

## Bugs fixed in the team's code

All of these were reproduced with a test before fixing them.

| # | File | Problem | Fix |
|---|------|---------|-----|
| 1 | `objects/Deck.java` | The constructor looped over **all** ranks and suits, so `numRanks`/`numSuits` were ignored: every game used 12 cards (J,Q,K,A × 3 suits) instead of 6. | Loop only over the first `numRanks` ranks and `numSuits` suits. |
| 2 | `game/LeducRules.java`, `objects/GameState.java` | No limit on raises. Two bots raised **499 times** in one hand. Standard Leduc allows at most 2 raises per round. | `MAX_RAISES_PER_ROUND = 2`. `GameState` counts raises (`raisesThisRound`, reset at every new round and hand). |
| 3 | `game/LeducRules.java` | A player who called all-in (fewer chips than needed) could never "match" the bet, so `isBettingRoundOver` never became true: **the game froze in an endless call/check loop**. | `allActiveBetsEqual` ignores all-in players (0 chips). An all-in player's only legal action is `CHECK`. |
| 4 | `game/LeducRules.java` | With 3+ players a fold counted as an action, but the folder was no longer counted as active, so **"P1 folds, P2 checks" ended the round before P3 could act**. | `FOLD` no longer calls `incrementActionsThisRound()`. |
| 5 | `game/GameFlow.java`, `game/Rules.java`, `game/LeducRules.java` | On a tie the first player found took the whole pot (J vs J: 21/19 instead of 20/20). An all-in player could also win chips they never matched. | New `Rules.determineWinners(state, contenders)` returns all best hands. `GameFlow.payShowdown()` pays the pot in layers (side pots) and splits ties. |
| 6 | `game/GameFlow.java`, `objects/GameState.java` | Round 2 continued with whoever was next after round 1, instead of starting again with the first player of the hand (standard Leduc). | New `GameState.startRoundFromFirstPlayer()`, called when round 2 starts. |
| 7 | `game/PlaceholderRules.java` (not used by the game) | `case CALL` computed the amount again *after* `bet()`, so 0 chips reached the pot, and it had no `break`, so every call also raised. | Compute the amount once, add the `break`. |
| 8 | `objects/Pot.java`, `objects/GameState.java` | The `Pot` was never emptied (it kept the chips of every hand played), and its content couldn't be read. | `Pot.reset()`, called in `resetForNewHand()`, plus `getAmount()` / `getPlayers()`. |

## Deck options (ranks, suits) and players

| File | Change |
|------|--------|
| `objects/Suit.java` | `HEARTS` renamed to `DIAMONDS` to match the card designs. Order: Diamonds, Spades, Clubs. |
| `objects/Rank.java` | `TEN(10)` added. It is last in the list because the deck takes the first N ranks: 3 = J Q K, 4 = + A, 5 = + 10. Card strength only uses `getValue()`, so the 10 is still the lowest card. |
| `game/Main.java` (console) | 2 to 4 players (was 2 or 3, 4th name "Diana"). Asks for the number of ranks (3–5) and suits (2–3) like the GUI's deck menu, instead of "extra rank / extra suit" yes/no. New helper `askIntBetween()`; `yesOrNo()` is no longer used. |

Small additions:
- `LeducRules.getRaiseAmount()` is now `public`, so the GUI can show "Raise 4" on the button.
- `pom.xml`: Java version 17 and UTF-8 (without it VS Code/Maven use an old default that can't compile
  the bridge), plus the jar's main class (`leduc.Launcher`).

## New code (GUI connection), in `src/main/java/leduc`

- `Launcher.java`: start the game here. Opens the Godot window and runs the engine.
- `bridge/GuiMatch.java`: runs the team's `GameFlow` on its own thread. Each seat gets a `PlayerAgent`.
  `HumanSeat` waits for the GUI's buttons. `BotSeat` waits for the GUI's short delay, then asks the
  real bot (the team's `RandomAgent`). It also turns the `GameState` into the JSON the GUI reads.
- `bridge/EngineSession.java`: reads the GUI's commands (`new ...`, `act raise`, `bot`, `next`).
  **To add a new bot**, return it in `createBot()` (and add its name in `godot/scripts/player_select.gd`).
- `bridge/Main.java`: used when Godot starts Java (F5 in the Godot editor). It sends `System.out`
  (`GameFlow`'s log) to `System.err`, so the log shows up in Godot's Output panel.

The previous placeholder engine (`leduc/core/*`, `leduc/ai/*`) was deleted; the team's classes replace it.

## GUI changes (`godot/`)

New game = 2 screens:
1. `player_select`: **number of players (2 to 4), all human** (hot-seat), plus **ante goes up every N
   hands** (1, 2, 3, 5, 10, 20, like the console version) and **starting chips** (default 20).
2. `card_select`: the teammate's **deck setup** menu (ranks 3–5, suits 2–3, shows the deck size).
   Taken from his project with only these changes, each marked `# CHANGED (GUI merge)`: scene paths
   (`res://scenes/...`), "Hearts" → "Diamonds", "T" → "10". His bot choice was not taken over.

Table (`game.gd`): sends the options, shows the ante and hand number. Cards come from Java as rank + suit
(`Td` = 10 of diamonds); the file names are `Diamond10.png`, `SpadeA.png`, `ClubK.png`... Cards without a
picture are drawn as a placeholder with their name. Still to draw: `Diamond10`, `DiamondA`, `Spade10`,
`SpadeA`, `ClubJ`, `ClubQ`, `ClubK`, `ClubA`, `Club10`.

`game_config.gd`: merged with the teammate's (`num_ranks`, `num_suits`, `deck_size()`, `MAX_CARDS`).
Rules screen updated.

## How it was tested
- The team's console game, before and after.
- A test for each bug above, before and after the fix.
- Every deck option (3–5 ranks × 2–3 suits) gives the right cards (6 to 15).
- 1,500 random matches (~88,000 hands): 2–4 players, every deck size, rising antes.
  After every message: no chips appear or disappear, the player to act is in the hand and has chips,
  everyone gets their turn in round 1, the best hand wins (10 lowest, pair wins), and no match hangs.
- The full GUI in Godot 4.7.2, started from the Java Launcher: menu → 4 players → deck setup
  (5 ranks, 3 suits) → hot-seat game with pass screen, split pots, rising ante.

## Phase 2: testing environment for the bots

New code (nothing of the team's is replaced): `bots/BotRegistry.java`, `bots/HumanLikeAgent.java`,
`game/HandObserver.java`, `testing/` (BotTester, MatchRunner, TestConfig, BotStats),
`test-bots.sh` / `test-bots.bat`, `.vscode/launch.json`, `README_BOTS.md`.

Changes in the team's files (all marked `// CHANGED (testing env):` in the code):

| File | Change | Why |
|------|--------|-----|
| `objects/GameState.java` | New `viewFor(seat)`: a copy of the table with only what that player may see (own card; the other cards only at the showdown; a shuffled deck of the unseen cards) | Bots used to get the real `GameState`: they could read the other players' cards and the deck, or break the game by calling `deal()`/`bet()`. Tested with a cheating bot: it saw 0 cards and its changes had no effect. |
| `objects/GameState.java` | Keeps its `Random` and shuffles the deck with it; new `getNumRanks()` / `getNumSuits()` | Same seed = same cards, so every bot is tested on exactly the same deals. Bots need the deck size. |
| `objects/Deck.java` | New `shuffle(Random)` and `remove(Card)` | Used by the two points above. `shuffle()` without a parameter still works. |
| `game/GameFlow.java` | Bots get `state.viewFor(seat)` instead of `state`; after each hand, bots that implement `HandObserver` get `handFinished(...)` | Fair play, and learning bots can learn from the results. |
| `leduc/bridge/*` | The GUI's bots come from `BotRegistry`; a bot seat passes the view and forwards `handFinished` | A bot added for testing can also play in the GUI. |

Tested: every preset with `random` and `humanlike` (humanlike vs itself wins its fair share with 2, 3 and 4
players); a rule-based bot loaded by class name; a bot that cheats, throws exceptions and makes illegal moves;
the GUI protocol; 1,500 random matches with humans and human-like bots (no chips lost, the right winners);
the console version.
