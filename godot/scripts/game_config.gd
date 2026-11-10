extends Node

const MAX_CARDS := 10   # not used: the deck setup allows up to 5 ranks x 3 suits = 15 cards

var num_players: int = 2       # 2 to 4 human players (hot-seat on one computer)
var player_types: Array = []   # one per seat; only "Human" for now
var num_ranks: int = 3         # 3 = J Q K, 4 = + A, 5 = + 10   (chosen in card_select)
var num_suits: int = 2         # 2 = Diamonds + Spades, 3 = + Clubs

# Other options of the team's engine (same as the console version, game/Main.java)
var ante_every: int = 0        # the ante goes up (1, 2, 3, 5, 10, 20) every N hands; 0 = it stays 1
var starting_chips: int = 20


func deck_size() -> int:
	return num_ranks * num_suits


## The options part of the "new ..." command for the Java engine.
func engine_options() -> String:
	return "ranks=%d suits=%d anteevery=%d chips=%d" % [num_ranks, num_suits, ante_every, starting_chips]
