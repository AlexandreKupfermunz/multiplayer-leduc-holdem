extends Control

func _ready():
	$BackButton.pressed.connect(_on_back)

func _on_back():
	get_tree().change_scene_to_file("res://scenes/main_menu.tscn")
