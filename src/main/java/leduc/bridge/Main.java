package leduc.bridge;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Engine-only entry point, used when the game is started from the Godot editor (F5):
 * Godot then starts {@code java -cp leduc-holdem.jar leduc.bridge.Main} itself.
 * Commands arrive on stdin, one JSON reply per line goes to stdout.
 *
 * To play the game normally, run {@link leduc.Launcher} instead.
 *
 * stdout is the protocol, so System.out (used by the team's GameFlow for its log) is sent to
 * System.err here; the log then shows up in Godot's Output panel as "[java] ...".
 */
public class Main {
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(System.err); // keep every other println off the protocol
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        EngineSession session = new EngineSession();
        out.println(EngineSession.READY);
        String line;
        while ((line = in.readLine()) != null) {
            if (line.isBlank()) continue;
            String reply = session.handle(line);
            if (reply == null) break;
            out.println(reply);
        }
    }
}
