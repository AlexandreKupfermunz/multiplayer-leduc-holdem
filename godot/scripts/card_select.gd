extends Control

#change to the real name
const GAME_SCENE := "res://scenes/game.tscn"  # CHANGED (GUI merge): our scenes are in res://scenes/

@onready var ranks_option: OptionButton = $VBoxContainer/RanksRow/RanksOption
@onready var suits_option: OptionButton = $VBoxContainer/SuitsRow/SuitsOption
@onready var info_label: Label = $VBoxContainer/InfoLabel
@onready var start_button: Button = $VBoxContainer/StartButton
@onready var back_button: Button = $VBoxContainer/BackButton

func _ready() -> void:

	ranks_option.add_item("3 (J Q K)", 3)
	ranks_option.add_item("4 (J Q K A)", 4)
	ranks_option.add_item("5 (10 J Q K A)", 5)       # CHANGED (GUI merge): "T" -> "10"
	suits_option.add_item("2 (Diamonds, Spades)", 2) # CHANGED (GUI merge): our cards are Diamonds, not Hearts
	suits_option.add_item("3 (+ Clubs)", 3)

	#this is to restore previous choice if the user comes back
	ranks_option.select(ranks_option.get_item_index(GameConfig.num_ranks))
	suits_option.select(suits_option.get_item_index(GameConfig.num_suits))

	ranks_option.item_selected.connect(_on_changed)
	suits_option.item_selected.connect(_on_changed)
	start_button.pressed.connect(_on_start_pressed)
	back_button.pressed.connect(_on_back_pressed)
	_update_info()

func _on_changed(_index: int) -> void:
	_update_info()

#show deck size 
func _update_info() -> void:
	var cards := ranks_option.get_selected_id() * suits_option.get_selected_id()
	info_label.text = "Deck: %d cards" % cards

#save choice in GameConfig and moves to the game scene
func _on_start_pressed() -> void:
	GameConfig.num_ranks = ranks_option.get_selected_id()
	GameConfig.num_suits = suits_option.get_selected_id()
	print("Config: players=", GameConfig.num_players,
		" types=", GameConfig.player_types,
		" ranks=", GameConfig.num_ranks,
		" suits=", GameConfig.num_suits)
	if ResourceLoader.exists(GAME_SCENE):
		get_tree().change_scene_to_file(GAME_SCENE)
	else:
		print("Game scene not found: ", GAME_SCENE)

func _on_back_pressed() -> void:
	get_tree().change_scene_to_file("res://scenes/player_select.tscn") # CHANGED (GUI merge): path
