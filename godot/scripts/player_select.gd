extends Control

## Step 1 of a new game: how many players, who plays each seat (human or bot), plus the ante/chips options.
## Step 2 is the deck setup (card_select), which then starts the game.

# CHANGED (bots in GUI): who can play a seat. The bot names are the ones in bots.BotRegistry (Java).
const PLAYER_TYPES := ["Human", "random", "greedy", "humanlike", "ismcts", "qlearning"]

@onready var count_option: OptionButton = $VBoxContainer/CountOption
@onready var ante_every: SpinBox = $VBoxContainer/AnteEvery
@onready var starting_chips: SpinBox = $VBoxContainer/StartingChips
@onready var next_button: Button = $VBoxContainer/Buttons/NextButton
@onready var back_button: Button = $VBoxContainer/Buttons/BackButton

var seat_options = [] # CHANGED (bots in GUI): one dropdown per seat

func _ready():
	for n in [2, 3, 4]:
		count_option.add_item("%d players" % n, n)
	# Show what was chosen last time (coming back from a game)
	count_option.select(count_option.get_item_index(GameConfig.num_players))
	ante_every.value = GameConfig.ante_every
	starting_chips.value = GameConfig.starting_chips
	next_button.pressed.connect(_on_next)
	back_button.pressed.connect(_on_back)
	count_option.item_selected.connect(_on_count_changed)
	_add_seat_options()
	_on_count_changed(0)

# CHANGED (bots in GUI): adds "Player 1: Human", "Player 2: qlearning", ... under the player count.
func _add_seat_options():
	for i in 4:
		var option = OptionButton.new()
		for type in PLAYER_TYPES:
			option.add_item("Player %d: %s" % [i + 1, type])
		if i > 0:
			option.select(PLAYER_TYPES.find("qlearning")) # player 1 is you, the others are bots
		$VBoxContainer.add_child(option)
		$VBoxContainer.move_child(option, count_option.get_index() + 1 + i)
		seat_options.append(option)

# CHANGED (bots in GUI): only show a dropdown for the seats that are playing.
func _on_count_changed(_index):
	for i in seat_options.size():
		seat_options[i].visible = i < count_option.get_selected_id()

# Save choices into GameConfig, then choose the deck.
func _on_next():
	var n = count_option.get_selected_id()
	GameConfig.num_players = n
	GameConfig.player_types = []
	for i in n:
		GameConfig.player_types.append(PLAYER_TYPES[seat_options[i].selected]) # CHANGED: was always "Human"
	GameConfig.ante_every = int(ante_every.value)
	GameConfig.starting_chips = int(starting_chips.value)
	get_tree().change_scene_to_file("res://scenes/card_select.tscn")

func _on_back():
	get_tree().change_scene_to_file("res://scenes/main_menu.tscn")
