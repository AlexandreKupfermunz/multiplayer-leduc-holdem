package leduc;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import leduc.bridge.EngineSession;

/**
 * Start the game from here (Run in IntelliJ, or: java -jar leduc-holdem.jar).
 *
 * Java opens the Godot window as a child process and stays the game engine:
 * Godot prints commands to its stdout as "LEDUC> act raise", we write the JSON reply
 * to Godot's stdin. Everything runs locally, there is no server.
 *
 * Where the GUI is looked up, in this order:
 *  1. an exported game next to the jar or working dir: game/windows/LeducHoldem.exe,
 *     game/macos/LeducHoldem.app or game/linux/LeducHoldem.x86_64 (the folder of the player's OS),
 *     or directly in game/. package.bat builds this folder with the Windows and macOS versions.
 *  2. the Godot project (godot/project.godot) opened with the Godot editor binary, found via
 *     --godot=PATH argument, the GODOT environment variable, godot=PATH in launcher.properties,
 *     or "godot" on the PATH
 */
public class Launcher {
    public static final String COMMAND_PREFIX = "LEDUC> ";
    private static final String GAME_NAME = "LeducHoldem";

    public static void main(String[] args) throws Exception {
        List<String> command = findGui(args);
        command.add("--");
        command.add("--hosted"); // tells JavaBridge.gd that Java is the parent process
        System.err.println("[launcher] starting " + String.join(" ", command));

        Process godot;
        try {
            godot = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        } catch (IOException e) {
            fail("Could not start Godot: " + e.getMessage());
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(godot::destroy));

        PrintStream toGui = new PrintStream(godot.getOutputStream(), true, StandardCharsets.UTF_8);
        BufferedReader fromGui = new BufferedReader(
                new InputStreamReader(godot.getInputStream(), StandardCharsets.UTF_8));
        EngineSession session = new EngineSession();
        toGui.println(EngineSession.READY);

        String line;
        while ((line = fromGui.readLine()) != null) {
            if (!line.startsWith(COMMAND_PREFIX)) {
                System.out.println("[godot] " + line); // normal Godot print() output
                continue;
            }
            String reply = session.handle(line.substring(COMMAND_PREFIX.length()));
            if (reply == null) break;
            toGui.println(reply);
        }
        toGui.close(); // lets Godot's stdin reader finish so the window can close
        System.exit(godot.waitFor());
    }

    private static List<String> findGui(String[] args) throws IOException {
        Set<File> bases = baseDirs();

        for (File base : bases) {
            for (File dir : List.of(new File(base, "game/" + osFolder()), new File(base, "game"))) {
                File exported = findExportedGame(dir);
                if (exported != null) return new ArrayList<>(List.of(exported.getPath()));
            }
        }

        File project = null;
        for (File base : bases) {
            if (new File(base, "godot/project.godot").isFile()) { project = new File(base, "godot"); break; }
            if (new File(base, "project.godot").isFile()) { project = base; break; }
        }
        if (project == null) fail("Could not find game/" + GAME_NAME + " or godot/project.godot");

        return new ArrayList<>(List.of(findGodotEditor(args, bases), "--path", project.getPath()));
    }

    private static String findGodotEditor(String[] args, Set<File> bases) throws IOException {
        for (String a : args)
            if (a.startsWith("--godot=")) return macBinary(clean(a.substring("--godot=".length())));
        String env = System.getenv("GODOT");
        if (env != null && !env.isBlank()) return macBinary(clean(env));
        for (File base : bases) {
            File props = new File(base, "launcher.properties");
            if (!props.isFile()) continue;
            // Read the line ourselves instead of java.util.Properties, which would treat the
            // backslashes in a Windows path (C:\Users\...) as escape characters.
            for (String line : Files.readAllLines(props.toPath(), StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.startsWith("godot=") && !clean(line.substring(6)).isEmpty())
                    return macBinary(clean(line.substring(6)));
            }
        }
        return "godot";
    }

    /** Trims and removes the quotes Windows adds with "Copy as path". */
    private static String clean(String path) {
        path = path.trim();
        if (path.length() >= 2 && path.startsWith("\"") && path.endsWith("\""))
            path = path.substring(1, path.length() - 1).trim();
        return path;
    }

    /** Accept "Godot.app" on macOS and point at the real binary inside it. */
    private static String macBinary(String path) {
        File app = new File(path);
        if (path.endsWith(".app") && app.isDirectory()) {
            File[] bins = new File(app, "Contents/MacOS").listFiles();
            if (bins != null && bins.length > 0) return bins[0].getPath();
        }
        return path;
    }

    /** "windows", "macos" or "linux": the folder under game/ with the export for this computer. */
    private static String osFolder() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "macos";
        return "linux";
    }

    private static File findExportedGame(File dir) {
        // Godot names the macOS app after the project ("Leduc Hold'em.app"), so take any .app here
        File[] apps = dir.listFiles(f -> f.isDirectory() && f.getName().endsWith(".app"));
        if (apps != null && apps.length > 0) {
            File app = apps[0];
            File binary = new File(macBinary(app.getPath()));
            prepareMacApp(app, binary);
            return binary;
        }
        String[] names = {GAME_NAME + ".exe", GAME_NAME + ".x86_64", GAME_NAME + ".arm64", GAME_NAME};
        for (String n : names) {
            File f = new File(dir, n);
            // a zip made on Windows doesn't keep the "executable" flag, so put it back
            if (f.isFile() && !f.canExecute()) f.setExecutable(true);
            if (f.isFile() && f.canExecute()) return f;
        }
        return null;
    }

    /**
     * A zip made on Windows loses the "executable" flag of the binary inside the .app, and macOS
     * blocks apps from a downloaded zip that aren't signed by a paid Apple developer account
     * (quarantine). Fix both for our own game so it starts without the player opening a terminal.
     */
    private static void prepareMacApp(File app, File binary) {
        if (!binary.canExecute()) binary.setExecutable(true);
        try {
            new ProcessBuilder("/usr/bin/xattr", "-dr", "com.apple.quarantine", app.getPath())
                    .redirectErrorStream(true).start().waitFor();
        } catch (IOException e) {
            System.err.println("[launcher] could not run xattr: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Working directory, the jar's folder, and a few parents of each. */
    private static Set<File> baseDirs() {
        Set<File> dirs = new LinkedHashSet<>();
        addWithParents(dirs, new File("").getAbsoluteFile());
        try {
            File code = new File(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            addWithParents(dirs, code.isFile() ? code.getParentFile() : code);
        } catch (URISyntaxException | SecurityException ignored) {
        }
        return dirs;
    }

    private static void addWithParents(Set<File> dirs, File dir) {
        for (int i = 0; i < 4 && dir != null; i++, dir = dir.getParentFile()) dirs.add(dir);
    }

    private static void fail(String message) {
        System.err.println("[launcher] " + message);
        System.err.println("[launcher] Set the Godot path: --godot=PATH, the GODOT environment variable,"
                + " or godot=PATH in launcher.properties");
        System.exit(1);
    }
}
