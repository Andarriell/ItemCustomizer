package fr.andariell.itemcustomizer.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecorTitleTest {

    private static final TextColor LIGHT = TextColor.color(0xF3E2C0), DARK = TextColor.color(0x3B2414);

    private static Component title(String miniMessage, int rows) {
        return title(miniMessage, rows, LIGHT);
    }

    private static Component title(String miniMessage, int rows, TextColor color) {
        return DecorTitle.of(MiniMessage.miniMessage().deserialize(miniMessage), rows, color);
    }

    private static TextColor textColor(Component title) {
        return title.children().getLast().color();
    }

    @Test
    void imageFirstThenText() {
        Component title = title("<dark_aqua><bold>Actions", 6);
        TranslatableComponent image = (TranslatableComponent) title.children().getFirst();
        assertEquals("itemcustomizer.decor.6", image.key());
        assertEquals("", image.fallback(), "sans l'image, le nom de la traduction s'écrirait dans le titre");
        assertNotNull(image.style().font());
        assertEquals("itemcustomizer:decor", image.style().font().asString());
        assertEquals("Actions", ((TextComponent) title.children().getLast()).content());
        assertEquals("itemcustomizer.decor.3", ((TranslatableComponent) title("x", 3).children().getFirst()).key());
    }

    @Test
    void textIsCentered() {
        // « Actions » : A c t i o n s = 6+6+4+2+6+6+6, moins l'espace de la dernière lettre.
        assertEquals(35, DecorTitle.width("Actions"));
        for (int wanted = 12; wanted <= 80; wanted++) {
            int pixels = 0;
            for (Component part : DecorTitle.shift(wanted).children()) {
                pixels += ((TextComponent) part).content().length() * (part.hasDecoration(TextDecoration.BOLD) ? 5 : 4);
            }
            assertEquals(wanted, pixels);
        }
    }

    @Test
    void longTitleIsCut() {
        String cut = DecorTitle.fit("Bibliothèque : marteau_du_pere_noel_2026");
        assertTrue(cut.endsWith("…") && cut.startsWith("Bibliothèque : marteau"), cut);
        assertTrue(DecorTitle.width(cut) <= DecorTitle.MAX_WIDTH, cut);
        String emoji = DecorTitle.fit("😀".repeat(30));
        assertEquals(emoji.length() - 1, emoji.codePoints().filter(c -> c == 0x1F600).count() * 2, "emoji coupé en deux");
    }

    @Test
    void deletingStaysRed() {
        for (TextColor color : List.of(LIGHT, DARK)) {
            assertEquals(color, textColor(title("<dark_aqua><bold>Actions", 6, color)));
            TextColor red = textColor(title("<dark_red><bold>Supprimer « x » ?", 6, color));
            assertNotEquals(color, red);
            assertTrue(red.red() > 2 * red.blue(), red.asHexString());
            assertEquals(color.red() > 128, red.green() > 100, "rouge clair avec un titre clair, foncé avec un titre foncé");
        }
    }

    /** Un titre ajouté plus tard et trop long serait coupé dans le bandeau : mieux vaut le savoir ici. */
    @Test
    void ourTitlesFit() throws IOException {
        Pattern titles = Pattern.compile("\"((?:<dark_aqua>|<dark_red>)<bold>[^\"]+)\"");
        List<String> found = new ArrayList<>(), tooLong = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith("Menu.java")).toList()) {
                Matcher m = titles.matcher(Files.readString(file));
                while (m.find()) {
                    String text = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(m.group(1)));
                    found.add(text);
                    if (DecorTitle.width(text) > DecorTitle.MAX_WIDTH) tooLong.add(text);
                }
            }
        }
        assertTrue(found.size() > 30, "titres non trouvés : " + found);
        assertEquals(List.of(), tooLong);
    }
}
