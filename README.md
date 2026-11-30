# Leduc Hold'em – Group 02 (Project 2-1 DSAI)

Leduc Hold'em for 2–4 players, with a Java game engine, AI bots and a Godot GUI.

## Where are the algorithms?

| Bot | File |
|---|---|
| Random | `src/main/java/game/RandomAgent.java` |
| Greedy | `src/main/java/game/GreedyAgent.java` |
| Human-like (reference) | `src/main/java/bots/HumanLikeAgent.java` |
| **Q-learning** (Machine Learning) | `src/main/java/bots/QLearningAgent.java` + `QLearningTrainer.java` |
| **ISMCTS** (Adversarial Search) | `src/main/java/bots/IsmctsAgent.java` |

- All bots are listed in `src/main/java/bots/BotRegistry.java`.
- The test environment is in `src/main/java/testing/` (`BotTester.java`).
- The game rules are in `src/main/java/game/LeducRules.java` and `src/main/java/objects/GameState.java`.

## Requirements
- Java JDK 17 or newer
- Godot 4.7 (for GUI)

## Test the bots (no GUI needed)
From this folder, on Windows (use `test-bots.sh` on macOS/Linux):
```
test-bots.bat --bots random,greedy,humanlike,qlearning,ismcts --suite --games 500
```
This compiles the code, plays every bot against the human-like bot in 6 settings and prints the results.
`test-bots.bat --help` shows all options.

## Play the game (GUI)
1. Compile: `build.bat` (or `build.sh`).
2. Open the `godot` folder in Godot 4.7 and press **F5**.
3. In the menu, choose Human or a bot for each seat.