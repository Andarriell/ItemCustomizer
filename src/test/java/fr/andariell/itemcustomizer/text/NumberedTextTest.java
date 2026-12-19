package fr.andariell.itemcustomizer.text;

import fr.andariell.itemcustomizer.text.NumberedText.Line;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NumberedTextTest {

    private static List<Line> read(String typed) {
        return NumberedText.read(typed, 2, 3);
    }

    private static Line line(int from, String text) {
        return new Line(from, text);
    }

    @Test
    void writtenThenReadBack() {
        String text = NumberedText.write(List.of("a", "", "c"), 2);
        assertEquals("2│ a\n3│ \n4│ c", text);
        assertEquals(List.of(line(0, "a"), line(1, ""), line(2, "c")), read(text));
        assertEquals("1│ ", NumberedText.write(List.of(), 1), "description vide : la première ligne est déjà numérotée");
        assertEquals(List.of(line(-1, "a")), NumberedText.read("1│ a", 1, 0));
    }

    /** Les effets suivent le numéro, pas la place. */
    @Test
    void linesAddedRemovedOrMoved() {
        assertEquals(List.of(line(0, "a"), line(-1, "nouvelle"), line(1, "b"), line(2, "c")), read("2│ a\nnouvelle\n3│ b\n4│ c"));
        assertEquals(List.of(line(0, "a"), line(2, "c")), read("2│ a\n4│ c"));
        assertEquals(List.of(line(2, "c"), line(0, "a"), line(1, "b")), read("4│ c\n2│ a\n3│ b"));
        assertEquals(List.of(line(0, "a"), line(0, "a"), line(1, "b"), line(2, "c")), read("2│ a\n2│ a\n3│ b\n4│ c"), "une copie garde les effets");
        assertEquals(List.of(line(0, "a"), line(-1, "ajoutée"), line(2, "c"), line(1, "b")), read("2│ a\n9│ ajoutée\n4│ c\n3│ b"));
    }

    @Test
    void numbersErasedByMistake() {
        assertEquals(List.of(line(0, "a"), line(1, "b"), line(2, "c")), read("2│ a\nb\n 4 │c"));
        assertEquals(List.of(line(0, "a"), line(1, "b"), line(2, "c"), line(-1, "d")), read("a\nb\nc\nd"));
        assertEquals(List.of(line(-1, "3 pommes"), line(0, "a"), line(1, "b"), line(2, "c")), read("3 pommes\n2│ a\n3│ b\n4│ c"));
    }

    /** « Ajouter une ligne » donne un numéro à la nouvelle : elle ne prend pas les effets d'une ligne retirée en même temps. */
    @Test
    void aNumberNobodyHadIsANewLine() {
        assertEquals(List.of(line(0, "a"), line(1, "b"), line(-1, "d")), read("2│ a\n3│ b\n5│ d"));
        assertEquals(List.of(line(0, "a"), line(1, "b"), line(2, "c")), read("2│ a\n3│ b\n4│ c\n5│ "), "rien d'écrit : rien d'ajouté");
    }

    @Test
    void emptyLinesAtTheEndAreDropped() {
        assertEquals(List.of(line(0, "a")), read("2│ a\n\n  "));
        assertEquals(List.of(line(0, "a"), line(1, "")), read("2│ a\n3│ "), "une ligne vide numérotée est voulue");
        assertEquals(List.of(line(0, "a"), line(-1, ""), line(1, "b"), line(2, "")), read("2│ a\n\n3│ b\n4│ "));
        assertEquals(List.of(), read(""));
    }
}
