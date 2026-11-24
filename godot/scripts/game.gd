extends Control
## The table. It only *shows* the state that Java sends and forwards button clicks.
## All rules, chips and bots live in Java -- never duplicate game logic here.
## Who plays is chosen in the menu (player_select) and stored in GameConfig.

# --- Card art: CHANGE FILE NAMES HERE ---------------------------------------------
# Java sends each card as rank + suit letter, e.g. "Ks" (King of spades) or "Qd" (Queen of diamonds).
# _card_file() turns that into your file name: "Ks" -> SpadeK.png, "Qd" -> DiamondQ.png, "Tc" -> Club10.png.
# Ranks (deck setup): J Q K, + A (4 ranks), + T = 10 (5 ranks). Suits: d, s, + c (3 suits).
# Cards without a picture yet (e.g. ClubJ.png, Club10.png) are drawn as a placeholder with their name.
# The transparent border around each PNG is trimmed automatically.
const CARD_DIR := "res://assets/cards/"
const SUIT_NAMES := {"d": "Diamond", "s": "Spade", "c": "Club"}
const RANK_NAMES := {"T": "10", "J": "J", "Q": "Q", "K": "K", "A": "A"}
const BACK_FILE := "Back"                             # card back: Back.png
# ----------------------------------------------------------------------------------

# --- Chip art ---------------------------------------------------------------------
# Java sends how many 1, 5, 10 and 25 chips make up a player's stack and bet (objects/Chips.java).
# They are drawn in piles of up to 5: Tokken25.png (1 chip), Tokken25Stack2.png ... Tokken25Stack5.png.
const CHIP_DIR := "res://assets/chips/"
const CHIP_VALUES := [1, 5, 10, 25]                   # same order as the counts from Java
const CHIPS_PER_PILE := 5
# ----------------------------------------------------------------------------------

const HIGHLIGHT := Color(1, 0.85, 0.3)

## Where each seat goes inside TableArea (640x360, centered on screen): the top-left corner of the
## seat, and the box for the chips it has bet (bottom-aligned, so the chips stand on the same line).
## Top/bottom seats bet to the left of their card, side seats under their name.
const BOTTOM := [Vector2(250, 236), Rect2(110, 258, 134, 46), BoxContainer.ALIGNMENT_END]
const TOP := [Vector2(250, 32), Rect2(110, 54, 134, 46), BoxContainer.ALIGNMENT_END]
const LEFT := [Vector2(8, 136), Rect2(8, 236, 134, 46), BoxContainer.ALIGNMENT_BEGIN]
const RIGHT := [Vector2(464, 136), Rect2(464, 236, 170, 46), BoxContainer.ALIGNMENT_BEGIN]
## Per player count. Seat 0 (Player 1) is always at the bottom, the others follow clockwise.
const LAYOUT := {
	2: [BOTTOM, TOP],
	3: [BOTTOM, LEFT, RIGHT],
	4: [BOTTOM, LEFT, TOP, RIGHT],
}

@onready var seats: Array = [$TableArea/Seat0, $TableArea/Seat1, $TableArea/Seat2, $TableArea/Seat3]
@onready var bets: Array = [$TableArea/Bet0, $TableArea/Bet1, $TableArea/Bet2, $TableArea/Bet3]
@onready var board_card: TextureRect = $TableArea/BoardCard
@onready var event_label: Label = $TableArea/EventLabel
@onready var hand_label: Label = $InfoBar/Margin/Row/HandLabel
@onready var round_label: Label = $InfoBar/Margin/Row/RoundLabel
@onready var ante_label: Label = $InfoBar/Margin/Row/AnteLabel
@onready var pot_label: Label = $InfoBar/Margin/Row/PotLabel
@onready var action_buttons := {
	"fold": $TableArea/Buttons/Fold, "check": $TableArea/Buttons/Check,
	"call": $TableArea/Buttons/Call, "raise": $TableArea/Buttons/Raise,
}
@onready var next_hand_button: Button = $TableArea/Buttons/NextHand
@onready var game_over: Control = $GameOver
@onready var pass_screen: Control = $PassScreen
@onready var bot_timer: Timer = $BotTimer

var _types: Array = []
var _state: Dictionary = {}
## Hot-seat: the seat whose card may be shown right now (-1 = nobody). Set when that player
## clicks "Show my card" on the pass screen, so nobody sees another player's card.
var _viewer := -1
var _texture_cache: Dictionary = {}
var _placeholder_cache: Dictionary = {}


func _ready() -> void:
	# Running this scene on its own (F6) skips the menu, so fall back to a default match.
	_types = GameConfig.player_types if not GameConfig.player_types.is_empty() else ["Human", "Human"]
	for i in seats.size():
		seats[i].visible = i < _types.size()
		bets[i].visible = i < _types.size()
		if i < _types.size():
			var place: Array = LAYOUT[_types.size()][i]
			seats[i].position = place[0]
			bets[i].position = place[1].position
			bets[i].size = place[1].size
			bets[i].alignment = place[2]

	JavaBridge.state_received.connect(_on_state)
	JavaBridge.engine_error.connect(_on_engine_error)
	for action in action_buttons:
		action_buttons[action].pressed.connect(JavaBridge.send.bind("act " + action))
	next_hand_button.pressed.connect(JavaBridge.send.bind("next"))
	bot_timer.timeout.connect(JavaBridge.send.bind("bot"))
	$InfoBar/Margin/Row/MenuButton.pressed.connect(_back_to_menu)
	$GameOver/Panel/VBox/BackToMenu.pressed.connect(_back_to_menu)
	$GameOver/Panel/VBox/PlayAgain.pressed.connect(_start_match)
	$PassScreen/VBox/ShowCard.pressed.connect(_on_show_card)

	_start_match()


func _start_match() -> void:
	game_over.visible = false
	pass_screen.visible = false
	_viewer = -1
	_set_buttons_enabled([])
	next_hand_button.visible = false
	event_label.text = "Dealing..."
	JavaBridge.send("new %s %s" % [
		" ".join(_types.map(func(t): return str(t).to_lower())), GameConfig.engine_options()])


func _back_to_menu() -> void:
	get_tree().change_scene_to_file("res://scenes/main_menu.tscn")


func _on_state(state: Dictionary) -> void:
	_state = state
	var players: Array = state["players"]
	var current := int(state["current"])
	var hot_seat := players.filter(func(p): return not p["isBot"]).size() >= 2

	pass_screen.visible = false
	if state["phase"] != "betting":
		_viewer = -1
	elif hot_seat and not players[current]["isBot"] and current != _viewer:
		_viewer = -1 # hide the previous player's card before handing over the computer
		$PassScreen/VBox/LastMove.text = state["event"]
		$PassScreen/VBox/Title.text = "%s's turn" % _seat_name(current)
		$PassScreen/VBox/Hint.text = "Pass the computer to %s.\nEveryone else, look away!" % _seat_name(current)
		pass_screen.visible = true
	_render(state)


func _on_show_card() -> void:
	_viewer = int(_state["current"])
	pass_screen.visible = false
	_render(_state)


func _render(state: Dictionary) -> void:
	var players: Array = state["players"]
	var phase: String = state["phase"]
	var hand_over := phase != "betting"
	var current := int(state["current"])

	for i in players.size():
		_show_seat(i, state)
	_show_card(board_card, state["board"])
	hand_label.text = "Hand %d" % state["hand"]
	round_label.text = "Round %d" % state["round"]
	ante_label.text = "Ante %d" % state["ante"]
	pot_label.text = "Pot %d" % state["pot"]

	var text: String = state["event"]
	if not hand_over:
		text += "\n%s to act" % _seat_name(current)
	event_label.text = text

	_set_buttons_enabled([] if state["botTurn"] else state["legal"])
	action_buttons["call"].text = "Call %d" % state["toCall"] if state["toCall"] > 0 else "Call"
	action_buttons["raise"].text = "Raise %d" % state["raiseSize"] if state["raiseSize"] > 0 else "Raise"
	next_hand_button.visible = phase == "hand_over"

	if phase == "match_over":
		_show_match_over(players)
	if state["botTurn"]:
		bot_timer.start() # sends "bot" when it runs out, so bot moves don't feel instant


func _show_seat(i: int, state: Dictionary) -> void:
	var p: Dictionary = state["players"][i]
	var seat: Control = seats[i]
	var name_label: Label = seat.get_node("NameLabel")
	var info: Label = seat.get_node("InfoLabel")
	var to_act: bool = state["phase"] == "betting" and int(state["current"]) == i

	var tag := ""
	if p["out"]:
		tag = "  out"
	elif p["won"] > 0:
		tag = "  +%d" % p["won"]
	elif p["folded"]:
		tag = "  fold"
	name_label.text = _seat_name(i) + tag
	name_label.modulate = HIGHLIGHT if to_act or p["won"] > 0 else Color.WHITE
	info.text = "Chips %d  Bet %d" % [p["chips"], p["bet"]]
	if p["isBot"]:
		info.text = "%s\n%s" % [_types[i], info.text]

	seat.modulate.a = 0.4 if p["out"] else 1.0
	var card: TextureRect = seat.get_node("Top/Card")
	card.visible = not p["out"]
	card.modulate = Color(1, 1, 1, 0.5) if p["folded"] else Color.WHITE
	_show_card(card, p["card"] if _card_visible(i, state) else null)

	# Chips: the stack next to the card, the bet in front of the player. Once the hand is over
	# the pot has gone to the winner's stack, so the bets are cleared.
	_show_chips(seat.get_node("Top/Stack"), p["stackChips"])
	_show_chips(bets[i], p["betChips"] if state["phase"] == "betting" else [0, 0, 0, 0])


## Draws chip piles into a box: biggest value first, each value in piles of up to CHIPS_PER_PILE.
func _show_chips(box: HBoxContainer, counts: Array) -> void:
	for child in box.get_children():
		box.remove_child(child)
		child.queue_free()
	var piles := 0
	for v in range(CHIP_VALUES.size() - 1, -1, -1):
		var left := int(counts[v])
		while left > 0:
			var n := mini(left, CHIPS_PER_PILE)
			left -= n
			var pile := TextureRect.new()
			pile.texture = _chip_texture(CHIP_VALUES[v], n)
			pile.size_flags_vertical = Control.SIZE_SHRINK_END # stand on the same line
			pile.mouse_filter = Control.MOUSE_FILTER_IGNORE
			box.add_child(pile)
			piles += 1
	# A big stack (e.g. after winning a few hands) overlaps its piles so it stays on the table.
	box.add_theme_constant_override("separation", 2 if piles <= 5 else -8)


func _chip_texture(value: int, count: int) -> Texture2D:
	var name := "Tokken%d" % value if count == 1 else "Tokken%dStack%d" % [value, count]
	return _load_trimmed(CHIP_DIR + name + ".png")


## Which private cards may be on screen:
##  - one human: only theirs
##  - several humans (hot-seat): only the human about to act, after they clicked "Show my card"
##  - only bots: all of them (spectator) - after a showdown: everyone still in the hand
func _card_visible(i: int, state: Dictionary) -> bool:
	var players: Array = state["players"]
	var me: Dictionary = players[i]
	var in_hand := players.filter(func(p): return not p["folded"])
	if state["phase"] != "betting" and in_hand.size() > 1 and not me["folded"]:
		return true
	var humans := range(players.size()).filter(func(j): return not players[j]["isBot"])
	if humans.is_empty():
		return true
	if humans.size() == 1:
		return i == humans[0]
	return state["phase"] == "betting" and i == _viewer


func _show_match_over(players: Array) -> void:
	var winner := range(players.size()).filter(func(j): return not players[j]["out"])
	var result := "Match over"
	if winner.size() == 1:
		result = "%s wins the match!" % _seat_name(winner[0])
	$GameOver/Panel/VBox/ResultLabel.text = result
	game_over.visible = true
	next_hand_button.visible = false


func _seat_name(i: int) -> String:
	return "Player %d" % (i + 1)


func _set_buttons_enabled(legal: Array) -> void:
	for action in action_buttons:
		action_buttons[action].disabled = not legal.has(action)


func _on_engine_error(message: String) -> void:
	event_label.text = "Error: " + message


## File name (without .png) for a card id from Java, or the back when the card is hidden.
func _card_file(card_id) -> String:
	if card_id == null:
		return BACK_FILE
	var id := str(card_id)
	return SUIT_NAMES[id[1]] + RANK_NAMES[id[0]]


## Your card art from CARD_DIR with the transparent border cut off, or null if the file doesn't exist.
func _card_texture(name: String) -> Texture2D:
	return _load_trimmed(CARD_DIR + name + ".png")


## A PNG with the transparent border cut off, or null if the file doesn't exist.
func _load_trimmed(path: String) -> Texture2D:
	if _texture_cache.has(path):
		return _texture_cache[path]
	var tex: Texture2D = null
	if ResourceLoader.exists(path):
		tex = load(path)
	elif FileAccess.file_exists(path):
		# PNG was added but the Godot editor hasn't imported it yet: load it directly so it
		# still shows. (Open the editor once before exporting, or it won't be in the export.)
		var img := Image.load_from_file(ProjectSettings.globalize_path(path))
		if img:
			tex = ImageTexture.create_from_image(img)
	if tex:
		var used := tex.get_image().get_used_rect() # bounding box of the non-transparent pixels
		if used.has_area() and used.size != Vector2i(tex.get_size()):
			var trimmed := AtlasTexture.new()
			trimmed.atlas = tex
			trimmed.region = Rect2(used)
			tex = trimmed
	_texture_cache[path] = tex
	return tex


## Uses your pixel art if the file exists, otherwise a plain placeholder with the card name.
func _show_card(rect: TextureRect, card_id) -> void:
	var tex := _card_texture(_card_file(card_id))
	var label: Label = rect.get_node_or_null("Placeholder")
	if label == null:
		label = Label.new()
		label.name = "Placeholder"
		label.set_anchors_preset(Control.PRESET_FULL_RECT)
		label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
		label.add_theme_color_override("font_color", Color.BLACK)
		rect.add_child(label)
	if tex:
		rect.texture = tex
		label.text = ""
		return
	if not _placeholder_cache.has(card_id == null):
		var img := Image.create(56, 80, false, Image.FORMAT_RGBA8)
		img.fill(Color(0.6, 0.15, 0.15) if card_id == null else Color(0.95, 0.95, 0.9))
		_placeholder_cache[card_id == null] = ImageTexture.create_from_image(img)
	rect.texture = _placeholder_cache[card_id == null]
	label.text = "" if card_id == null else str(card_id)
