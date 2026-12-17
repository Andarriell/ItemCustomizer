package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.StartupBanner.Frame;
import fr.andariell.itemcustomizer.StartupBanner.Row;
import fr.andariell.itemcustomizer.StartupBanner.Tone;
import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupBannerTest {

    private static final List<Row> ROWS = List.of(
            new Row("Bibliothèque", "3 items", Tone.PLAIN),
            new Row("Commande", "/icustom", Tone.PLAIN));

    private static List<String> draw(Frame frame, List<Row> rows) {
        return StartupBanner.draw(frame, "1.2.3", "Andariell", "https://exemple.fr", rows).stream()
                .map(StartupBanner::plain).toList();
    }

    private static void assertClosed(List<String> lines) {
        assertEquals(1, lines.stream().mapToInt(String::length).distinct().count(), "lignes de même largeur :\n"
                + String.join("\n", lines));
    }

    @Test
    void frameIsClosedWhateverTheValues() {
        assertClosed(draw(Frame.LINES, ROWS));
        assertClosed(draw(Frame.PLAIN, ROWS));
        assertClosed(draw(Frame.LINES, List.of(new Row("x".repeat(40), "y".repeat(120), Tone.BAD))));
        assertClosed(StartupBanner.draw(Frame.LINES, "1", "", null, List.of()).stream().map(StartupBanner::plain).toList());
    }

    @Test
    void showsVersionAuthorAndState() {
        String text = String.join("\n", draw(Frame.LINES, ROWS));
        assertTrue(text.contains("Version 1.2.3 · par Andariell"), text);
        assertTrue(text.contains("Bibliothèque   3 items"), text);
        assertTrue(text.contains("Commande       /icustom"), text);
    }

    @Test
    void plainFrameWhenTheConsoleCannotDrawLines() {
        assertSame(Frame.LINES, Frame.forConsole("UTF-8", false));
        assertSame(Frame.LINES, Frame.forConsole("cp850", false), "console Windows française");
        assertSame(Frame.LINES, Frame.forConsole("cp437", false));
        assertSame(Frame.LINES, Frame.forConsole(null, false));
        assertSame(Frame.PLAIN, Frame.forConsole("windows-1252", false));
        assertSame(Frame.PLAIN, Frame.forConsole("US-ASCII", false), "Linux sans langue réglée");
        assertSame(Frame.PLAIN, Frame.forConsole("n'existe pas", false));
        assertSame(Frame.PLAIN, Frame.forConsole("UTF-8", true), "fenêtre de Paper : police à largeurs inégales");
        // Le cadre de secours ne doit lui-même contenir que des caractères que toute console connaît.
        String plain = String.join("", StartupBanner.draw(Frame.PLAIN, "1", "A", "site", List.of()).stream()
                .map(StartupBanner::plain).toList());
        assertTrue(Charset.forName("US-ASCII").newEncoder().canEncode(plain), plain);
    }

    @Test
    void frenchPlural() {
        assertEquals("0 item", StartupBanner.count(0, "item"));
        assertEquals("1 item", StartupBanner.count(1, "item"));
        assertEquals("2 items", StartupBanner.count(2, "item"));
    }
}
