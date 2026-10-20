# Leduc Hold'em: Java engine + Godot GUI (offline, no server)

```
leduc-holdem/
├── pom.xml                      Maven project (the team's), Java 17
├── src/main/java/
│   ├── game/                    the team's code: GameFlow, LeducRules, Rules, AnteSchedule, agents, console Main
│   ├── objects/                 the team's code: GameState, Player, Deck, Card, Hand, Pot, Rank, Suit, Action
│   └── leduc/
│       ├── Launcher.java        <- START THE GAME HERE
│       └── bridge/              connects the team's engine to the GUI (GuiMatch, EngineSession, Main)
├── godot/                       Godot 4.7 GUI: only shows the state and sends clicks
│   ├── scenes/                  main_menu → player_select (players) → card_select (deck) → game; rules, settings
│   ├── scripts/                 JavaBridge.gd (link to Java), game_config.gd (menu choices), one script per scene
│   └── assets/                  cards (SpadeK.png ...), chips (Tokken25Stack3.png ...), fonts, theme.tres
├── build.sh / build.bat         compile -> godot/engine/leduc-holdem.jar
├── CHANGES.md                   what was changed in the team's code, and why
└── launcher.properties.example  copy to launcher.properties and set your Godot path
```

## Run it
1. Install a JDK (17+) and Godot 4.7.
2. Copy `launcher.properties.example` to `launcher.properties` and put the path to your Godot `.exe`
   after `godot=`. Everyone has their own, it isn't committed. Instead you can also set the `GODOT`
   environment variable, or pass `--godot=PATH` as a program argument.
3. Open the `godot` folder in the Godot editor once, so it imports the images and the font.
   Do it again after adding new PNGs.
4. Start the game:
   - **VS Code / IntelliJ:** open this folder (it's a Maven project) and run `leduc.Launcher`.
   - **Terminal:** `build.sh` (or `build.bat`), then `java -jar godot/engine/leduc-holdem.jar`.
   - **Console version (no GUI):** run `game.Main`.
   - **F5 in the Godot editor** also works, after building the jar once with `build.sh`/`build.bat`.

## How it connects

```
 leduc.Launcher (Java)
        │  starts  godot --path godot/ -- --hosted
        ▼
 Godot prints  "LEDUC> act raise"  on its stdout  ──►  EngineSession → GuiMatch
 Godot reads   {"type":"state",...} on its stdin   ◄──  one JSON line per command
```

`GuiMatch` runs the team's `GameFlow` on its own thread. Every seat is a `PlayerAgent`:
a human seat waits for the GUI's buttons, and a bot seat lets the real bot (`RandomAgent`) choose.

| Command (one line) | Meaning |
|---|---|
| `new human human ranks=3 suits=2 anteevery=0 chips=20` | new match, one type per seat (2 to 4; the GUI only sends `human`, the engine also knows `randombot`). Options: `ranks=3/4/5` (J Q K, + A, + 10), `suits=2/3` (Diamonds + Spades, + Clubs), `anteevery=N` raises the ante (1,2,3,5,10) every N hands (0 = never), `chips=N` starting chips (max 100) |
| `act fold` `act check` `act call` `act raise` | move of the human whose turn it is |
| `bot` | the bot whose turn it is plays (Godot sends it after 0.8 s so it doesn't feel instant) |
| `next` | deal the next hand |
| `state` / `quit` | resend the state / stop |

Java answers each command with one line of JSON:
```json
{"type":"state","phase":"betting","hand":1,"ante":1,"round":1,"pot":4,"current":0,"botTurn":false,
 "board":null,"toCall":2,"raiseSize":2,"event":"Player 2 raises by 2","legal":["fold","call","raise"],
 "players":[{"name":"Player 1","type":"human","isBot":false,"chips":19,"bet":1,"stackChips":[9,2,0,0],"betChips":[1,0,0,0],"won":0,"folded":false,"out":false,"card":"Jd"},
            {"name":"Player 2","type":"human","isBot":false,"chips":17,"bet":3,"stackChips":[7,2,0,0],"betChips":[3,0,0,0],"won":0,"folded":false,"out":false,"card":"Qs"}]}
```
`phase` is `betting`, `hand_over` or `match_over`. Cards are rank + suit: `T J Q K A` (T = 10) + `d s c`
(diamonds, spades, clubs). The GUI maps them to the pictures in `game.gd` (`SUIT_NAMES`, `RANK_NAMES`),
e.g. `Td` → `Diamond10.png`.

**Rules for the team**
1. Java is the only source of truth. The GUI never computes chips, winners or legal moves; it only shows `legal`.
2. Adding a bot later: implement `game.PlayerAgent`, return it in `EngineSession.createBot()` under a new
   name, and put that name in `GameConfig.player_types` (set in `godot/scripts/player_select.gd`).
3. You can test the engine without Godot: `java -cp godot/engine/leduc-holdem.jar leduc.bridge.Main`,
   then type commands. Godot's `print()` shows in the Java console as `[godot] ...`, and Java's log shows
   in Godot's Output panel as `[java] ...` when started with F5.

## Shipping the game (players need Java 17+, not Godot)
1. Once: in the Godot editor, Editor → Manage Export Templates → Download and Install
   (the macOS export needs the full templates). The presets are in `godot/export_presets.cfg`.
2. Run `package.bat`. It builds the jar, exports both versions and zips them:
   ```
   dist/LeducHoldem.zip
   └── LeducHoldem/
       ├── leduc-holdem.jar                 players start this (double-click or java -jar)
       ├── README.txt                       from PLAYERS-README.txt
       └── game/
           ├── windows/LeducHoldem.exe
           └── macos/LeducHoldem.app
   ```
3. The Launcher picks `game/windows` or `game/macos` from the player's OS. On macOS it also sets the
   executable flag (lost in a zip made on Windows) and removes the download quarantine of the app,
   since the app isn't signed with a paid Apple developer account.
   Opening `LeducHoldem.exe` / `.app` directly also works: it finds `leduc-holdem.jar` a few folders up.

## Pixel art settings (already set in project.godot)
- Base resolution 640x360, window 1280x720, stretch mode `canvas_items`, aspect `expand`, fractional
  scaling (fills any window or screen; text is drawn at the real screen resolution so it stays sharp).
- Default texture filter = Nearest (keeps pixels sharp). Font: PressStart2P at 8 px (use multiples of 8),
  imported without antialiasing.
