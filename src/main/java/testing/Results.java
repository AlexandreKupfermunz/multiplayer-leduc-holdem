package testing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** creates a new row in a csv file in which important information of each run per bot is saved */
final class Results {
    /** separator and numbers might need to be changed depending on what language excel uses */
    private static final String SEPARATOR = ";"; // separator value in the csv file, change to "," for english 
    private static final Locale NUMBERS = Locale.GERMANY; // change to Locale.US for english
    
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String HEADER = String.join(SEPARATOR,
        "timestamp", "test", "players", "ranks", "suits", "startChips", "ante", "anteEvery",
        "opponent", "bot", "hands", "chipsPer100", "chipsPer100Margin"
    );
    
    private final Path file;

    Results(String filename) {
        this.file = Path.of(filename);
    }

    void log (TestConfig c, String bot, BotStats s) {
        String row = String.join(SEPARATOR,
            LocalDateTime.now().format(TIME), c.name, str(c.players), str(c.ranks), str(c.suits),
            str(c.chips), str(c.ante), str(c.anteEvery),
            c.opponent, bot, str(s.hands), num(s.chipsPer100()), num(s.chipsPer100Margin())
        );
        try {
            boolean newFile = !Files.exists(file);
            StringBuilder out = new StringBuilder();
            if (newFile) out.append(HEADER).append(System.lineSeparator());
            out.append(row).append(System.lineSeparator());
            Files.writeString(file, out, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND
            );
        } catch (IOException e) {
            System.err.println("Could not save results to " + e.getMessage() + " (is the file open in Excel?)");
        }
    }

    private static String str(long v) {
        return Long.toString(v);
    }

    private static String num(double v) {
        return String.format(NUMBERS, "%.2f", v);
    }
}
