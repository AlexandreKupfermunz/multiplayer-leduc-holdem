extends Control

func _ready():
	$VBoxContainer/PlayButton.pressed.connect(_on_play)
	$VBoxContainer/SettingsButton.pressed.connect(_on_settings)
	$VBoxContainer/RulesButton.pressed.connect(_on_rules)
	$VBoxContainer/ExitButton.pressed.connect(_on_exit)

func _on_play():
	get_tree().change_scene_to_file("res://scenes/player_select.tscn")

func _on_settings():
	get_tree().change_scene_to_file("res://scenes/settings.tscn")

func _on_rules():
	get_tree().change_scene_to_file("res://scenes/rules.tscn")

func _on_exit():
	get_tree().quit()
