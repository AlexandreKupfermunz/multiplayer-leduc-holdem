extends Control

## Step 1 of a new game: how many (human) players, plus the ante/chips options.
## Step 2 is the deck setup (card_select), which then starts the game.

@onready var count_option: OptionButton = $VBoxContainer/CountOption
@onready var ante_every: SpinBox = $VBoxContainer/AnteEvery
@onready var starting_chips: SpinBox = $VBoxContainer/StartingChips
@onready var next_button: Button = $VBoxContainer/Buttons/NextButton
@onready var back_button: Button = $VBoxContainer/Buttons/BackButton


func _ready():
	for n in [2, 3, 4]:
		count_option.add_item("%d players" % n, n)
	# Show what was chosen last time (coming back from a game)
	count_option.select(count_option.get_item_index(GameConfig.num_players))
	ante_every.value = GameConfig.ante_every
	starting_chips.value = GameConfig.starting_chips
	next_button.pressed.connect(_on_next)
	back_button.pressed.connect(_on_back)


# Save choices into GameConfig, then choose the deck.
# Only human players (hot-seat on one screen). The Java engine still supports bots: to bring them
# back, put e.g. "RandomBot" in player_types (see EngineSession.createBot()).
func _on_next():
	var n = count_option.get_selected_id()
	GameConfig.num_players = n
	GameConfig.player_types = []
	for i in n:
		GameConfig.player_types.append("Human")
	GameConfig.ante_every = int(ante_every.value)
	GameConfig.starting_chips = int(starting_chips.value)
	get_tree().change_scene_to_file("res://scenes/card_select.tscn")


func _on_back():
	get_tree().change_scene_to_file("res://scenes/main_menu.tscn")
