extends Control

func _ready():
	$BackButton.pressed.connect(_on_back)
	$VBoxContainer/FullscreenCheck.toggled.connect(_on_fullscreen)
	$VBoxContainer/VolumeSlider.value_changed.connect(_on_volume)

	# Show current state when opening the screen
	var is_full = DisplayServer.window_get_mode() == DisplayServer.WINDOW_MODE_FULLSCREEN
	$VBoxContainer/FullscreenCheck.button_pressed = is_full
	$VBoxContainer/VolumeSlider.value = db_to_linear(AudioServer.get_bus_volume_db(0))

func _on_fullscreen(on: bool):
	if on:
		DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_FULLSCREEN)
	else:
		DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_WINDOWED)

func _on_volume(value: float):
	AudioServer.set_bus_volume_db(0, linear_to_db(value))

func _on_back():
	get_tree().change_scene_to_file("res://scenes/main_menu.tscn")
