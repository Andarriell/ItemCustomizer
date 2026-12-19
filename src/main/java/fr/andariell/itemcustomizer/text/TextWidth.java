package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Largeur d'un texte dans la police de Minecraft 26.2, en pixels d'interface. Les lettres viennent de la police du jeu ; un
 * symbole qui n'est pas dans la liste est compté large (9), pour ne pas déborder.
 */
public final class TextWidth {

    private static final int USUAL = 6, UNKNOWN = 9;
    private static final Key GAME_FONT = Key.key("default");
    /** Lettres qui ne font pas 6 pixels, et symboles mesurés (l'espace après la lettre est compris). */
    private static final Map<Integer, Integer> WIDTHS = new HashMap<>();

    static {
        widths(2, "!',.:;i|¡¦·");
        widths(3, "`l´ìí’‘•");
        widths(4, " \"()*I[]t{}¨¹ÌÍÎÏîï");
        widths(5, "<>fkª°²³º“”");
        widths(6, "◆");
        widths(7, "@~«¶»Ð–€");
        widths(8, "¤©®¼½¾…★✦");
        widths(9, "—");
        widths(10, "ÆæŒœ");
    }

    private TextWidth() {
    }

    private static void widths(int width, String letters) {
        letters.codePoints().forEach(c -> WIDTHS.put(c, width));
    }

    /** Place prise par ce texte, espace après la dernière lettre compris : c'est ainsi que le jeu mesure une ligne. */
    public static int of(String text, boolean bold) {
        return text.codePoints().map(c -> WIDTHS.getOrDefault(c, c < 0x180 ? USUAL : UNKNOWN) + (bold ? 1 : 0)).sum();
    }

    /**
     * Même mesure pour un texte mis en forme. Un texte que le jeu traduit (nom d'origine d'un item) ou écrit dans une autre
     * police compte pour 0 : sa largeur dépend du client.
     */
    public static int of(Component text) {
        return lines(text).stream().mapToInt(width -> width).sum();
    }

    /**
     * Nombre de lignes de ce texte dans une fenêtre de cette largeur, à une près pour un long paragraphe : le jeu coupe
     * entre deux mots.
     */
    public static int rows(Component text, int width) {
        return lines(text).stream().mapToInt(line -> Math.max(1, Math.ceilDiv(line, width))).sum();
    }

    /** Largeur de chaque ligne. */
    private static List<Integer> lines(Component text) {
        List<Integer> lines = new ArrayList<>(List.of(0));
        measure(text, false, lines);
        return lines;
    }

    /**
     * Le texte entier a-t-il une largeur connue, et des lettres latines ou des symboles courants (U+2190 à U+27FF) seulement ?
     * Faux pour un texte traduit par le jeu, dans une autre police ou dans un autre alphabet.
     */
    public static boolean known(Component c) {
        Key font = c.font();
        return (font == null || font.equals(GAME_FONT)) && c instanceof TextComponent t
                && t.content().codePoints().allMatch(x -> x >= ' ' && x < 0x180 || x >= 0x2190 && x < 0x2800 || WIDTHS.containsKey(x))
                && c.children().stream().allMatch(TextWidth::known);
    }

    private static void measure(Component c, boolean inherited, List<Integer> lines) {
        Key font = c.font();
        if (font != null && !font.equals(GAME_FONT)) return;
        TextDecoration.State state = c.decoration(TextDecoration.BOLD);
        boolean bold = state == TextDecoration.State.NOT_SET ? inherited : state == TextDecoration.State.TRUE;
        if (c instanceof TextComponent t) {
            String[] parts = t.content().split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) lines.add(0);
                lines.set(lines.size() - 1, lines.getLast() + of(parts[i], bold));
            }
        }
        for (Component child : c.children()) measure(child, bold, lines);
    }
}
