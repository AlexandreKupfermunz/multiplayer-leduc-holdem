extends Node
## Autoload: the only link between the GUI and the Java engine. No network, no server.
##
## Two ways the game can start:
##  - hosted (normal): the Java Launcher started this Godot window with "-- --hosted".
##    We print commands to stdout as "LEDUC> <command>" and read replies from stdin.
##  - child (Godot editor, F5): we start "java -cp leduc-holdem.jar leduc.bridge.Main"
##    ourselves and talk through its stdin/stdout.
##
## Usage from any scene:
##     JavaBridge.state_received.connect(_on_state)
##     JavaBridge.send("new human human")

signal ready_received
signal state_received(state: Dictionary)
signal engine_error(message: String)

const JAR_NAME := "leduc-holdem.jar"
const COMMAND_PREFIX := "LEDUC> "   # must match Launcher.COMMAND_PREFIX

var _hosted := false
var _pid := -1
var _stdio: FileAccess
var _stderr: FileAccess
var _out_thread: Thread
var _err_thread: Thread
var _running := false
var engine_ready := false   # true once Java said hello; check this if you connect late


func _ready() -> void:
	_hosted = OS.get_cmdline_user_args().has("--hosted")
	if _hosted:
		_running = true
		_out_thread = Thread.new()
		_out_thread.start(_read_own_stdin)
	else:
		_start_engine()


func send(command: String) -> void:
	if not _running:
		engine_error.emit("Engine is not running")
		return
	if _hosted:
		print(COMMAND_PREFIX + command) # flush_stdout_on_print is on in project.godot
	else:
		_stdio.store_line(command)
		_stdio.flush()


func is_running() -> bool:
	return _running


# --- hosted mode: Java is our parent -------------------------------------------

func _read_own_stdin() -> void:
	var pending := ""
	while _running:
		var chunk := OS.read_string_from_stdin(4096)
		if chunk.is_empty():
			break # Java closed the pipe (or exited)
		pending += chunk
		if not pending.ends_with("\n") and chunk.length() >= 4096:
			continue # line longer than the buffer, keep reading
		for line in pending.split("\n", false):
			_dispatch.call_deferred(line.strip_edges())
		pending = ""
	_on_engine_stopped.call_deferred()


# --- child mode: we start Java (only used when running from the Godot editor) ---

func _jar_path() -> String:
	if OS.has_feature("editor"):
		return ProjectSettings.globalize_path("res://engine/" + JAR_NAME)
	# Exported game opened directly (double-click) instead of through the jar: look for the jar
	# next to the game and a few folders up, e.g. game/windows/LeducHoldem.exe -> ../../leduc-holdem.jar
	# or game/macos/LeducHoldem.app/Contents/MacOS/LeducHoldem -> 5 folders up.
	var dir := OS.get_executable_path().get_base_dir()
	for i in 6:
		if FileAccess.file_exists(dir.path_join(JAR_NAME)):
			return dir.path_join(JAR_NAME)
		dir = dir.get_base_dir()
	return OS.get_executable_path().get_base_dir().path_join(JAR_NAME)


func _start_engine() -> void:
	var jar := _jar_path()
	if not FileAccess.file_exists(jar):
		_fail.call_deferred("Engine jar not found: %s (run build.sh or build.bat first)" % jar)
		return
	var info := OS.execute_with_pipe("java", ["-cp", jar, "leduc.bridge.Main"])
	if info.is_empty():
		_fail.call_deferred("Could not start Java. Is Java installed and on the PATH?")
		return
	_stdio = info["stdio"]
	_stderr = info["stderr"]
	_pid = info["pid"]
	_running = true
	_out_thread = Thread.new()
	_out_thread.start(_read_stdout)
	_err_thread = Thread.new()
	_err_thread.start(_read_stderr)


## Runs on a background thread: get_line() blocks until Java prints a line.
func _read_stdout() -> void:
	while _running:
		var line := _stdio.get_line()
		if line.is_empty():
			if _stdio.get_error() != OK or not OS.is_process_running(_pid):
				break
			continue
		_dispatch.call_deferred(line) # hop back to the main thread
	_on_engine_stopped.call_deferred()


## Java's System.err goes to the Godot output panel -- handy for debugging.
func _read_stderr() -> void:
	while _running:
		var line := _stderr.get_line()
		if line.is_empty() and (_stderr.get_error() != OK or not OS.is_process_running(_pid)):
			break
		if not line.is_empty() and not line.begins_with("Picked up JAVA_TOOL_OPTIONS"):
			print("[java] ", line)


# --- shared ----------------------------------------------------------------------

func _dispatch(line: String) -> void:
	if line.is_empty():
		return
	var msg = JSON.parse_string(line)
	if typeof(msg) != TYPE_DICTIONARY:
		push_warning("Engine sent non-JSON line: " + line)
		return
	match msg.get("type", ""):
		"ready":
			engine_ready = true
			ready_received.emit()
		"state":
			state_received.emit(msg)
		"error":
			engine_error.emit(str(msg.get("message", "unknown error")))


func _fail(message: String) -> void:
	push_error(message)
	engine_error.emit(message)


func _on_engine_stopped() -> void:
	if not _running:
		return
	_running = false
	if _hosted:
		get_tree().quit() # the Java launcher is gone, nothing left to play against
	else:
		_fail("Java engine stopped")


func _exit_tree() -> void:
	if _running:
		send("quit") # hosted: Java then closes our stdin, which ends the reader thread
		_running = false
	if _pid > 0 and OS.is_process_running(_pid):
		OS.kill(_pid)
	for t in [_out_thread, _err_thread]:
		if t and t.is_started():
			t.wait_to_finish()
