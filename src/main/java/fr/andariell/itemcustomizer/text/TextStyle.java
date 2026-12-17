package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mise en forme réglée depuis le menu, sans balises à écrire : couleur unie ou dégradé, gras, italique, souligné,
 * barré. Elle s'écrit en tête du texte source ({@link TextSource}), devant le texte brut échappé, et se relit depuis
 * ce texte source. Un texte mis en forme autrement (balises ou codes &amp; tapés dans le chat, charte de rareté) n'est
 * pas de cette forme : on ne peut alors que deviner son style ({@link #guess}), et le régler le remplace.
 */
public record TextStyle(List<TextColor> colors, boolean bold, boolean italic, boolean underlined,
                        boolean strikethrough) {

    /** Couleurs d'un dégradé au plus (l'arc-en-ciel en utilise 6). */
    public static final int MAX_COLORS = 8;
    public static final TextStyle NONE = new TextStyle(List.of(), false, false, false, false);

    private static final Pattern PREFIX = Pattern.compile("(<bold>)?(<italic>)?(<underlined>)?(<strikethrough>)?"
            + "(?:<color:(#[0-9a-f]{6})>|<gradient((?::#[0-9a-f]{6}){2," + MAX_COLORS + "})>)?");

    public TextStyle {
        colors = List.copyOf(colors);
        if (colors.size() > MAX_COLORS) throw new IllegalArgumentException(MAX_COLORS + " couleurs au plus");
    }

    public TextStyle withColors(List<TextColor> c) {
        return new TextStyle(c, bold, italic, underlined, strikethrough);
    }

    public TextStyle with(TextDecoration d, boolean on) {
        return switch (d) {
            case BOLD -> new TextStyle(colors, on, italic, underlined, strikethrough);
            case ITALIC -> new TextStyle(colors, bold, on, underlined, strikethrough);
            case UNDERLINED -> new TextStyle(colors, bold, italic, on, strikethrough);
            case STRIKETHROUGH -> new TextStyle(colors, bold, italic, underlined, on);
            case OBFUSCATED -> this; // texte illisible : pas proposé pour un nom d'item
        };
    }

    public boolean has(TextDecoration d) {
        return switch (d) {
            case BOLD -> bold;
            case ITALIC -> italic;
            case UNDERLINED -> underlined;
            case STRIKETHROUGH -> strikethrough;
            case OBFUSCATED -> false;
        };
    }

    /** Balises écrites devant le texte (toujours dans le même ordre, pour pouvoir les relire). */
    public String prefix() {
        StringBuilder b = new StringBuilder();
        if (bold) b.append("<bold>");
        if (italic) b.append("<italic>");
        if (underlined) b.append("<underlined>");
        if (strikethrough) b.append("<strikethrough>");
        if (colors.size() == 1) {
            b.append("<color:").append(hex(colors.getFirst())).append('>');
        } else if (colors.size() > 1) {
            b.append("<gradient");
            for (TextColor c : colors) b.append(':').append(hex(c));
            b.append('>');
        }
        return b.toString();
    }

    /** « #rrggbb » en minuscules : la forme que {@link #read} relit (asHexString d'Adventure écrit en majuscules). */
    public static String hex(TextColor c) {
        return String.format("#%06x", c.value());
    }

    /** Texte source complet : ce style appliqué au texte brut {@code plain} (échappé, jamais lu comme balises). */
    public String apply(String plain) {
        return prefix() + Msg.escape(plain);
    }

    /**
     * Style d'un texte source écrit par {@link #apply} pour ce texte brut, ou null s'il a été mis en forme autrement.
     * La vérification finale (on réécrit et on compare) écarte tout texte qui ressemblerait seulement à cette forme.
     */
    public static TextStyle read(String source, String plain) {
        if (source == null || plain == null) return null;
        Matcher m = PREFIX.matcher(source);
        if (!m.lookingAt()) return null;
        List<TextColor> colors = new ArrayList<>();
        if (m.group(5) != null) colors.add(TextColor.fromHexString(m.group(5)));
        if (m.group(6) != null) {
            for (String hex : m.group(6).substring(1).split(":")) colors.add(TextColor.fromHexString(hex));
        }
        TextStyle style = new TextStyle(colors, m.group(1) != null, m.group(2) != null, m.group(3) != null,
                m.group(4) != null);
        return style.apply(plain).equals(source) ? style : null;
    }

    /**
     * Style approché d'un texte mis en forme autrement : une couleur si tout le texte a la même, la première et la
     * dernière en dégradé sinon, et les mises en forme présentes sur tout le texte.
     */
    public static TextStyle guess(Component text) {
        List<TextColor> seen = new ArrayList<>();
        Map<TextDecoration, Boolean> all = new EnumMap<>(TextDecoration.class);
        for (TextDecoration d : TextDecoration.values()) all.put(d, true);
        boolean[] any = {false};
        walk(text, null, new EnumMap<>(TextDecoration.class), seen, all, any);
        if (!any[0]) return NONE;
        List<TextColor> colors = seen.isEmpty() ? List.of()
                : seen.getFirst().equals(seen.getLast()) ? List.of(seen.getFirst())
                : List.of(seen.getFirst(), seen.getLast());
        return new TextStyle(colors, all.get(TextDecoration.BOLD), all.get(TextDecoration.ITALIC),
                all.get(TextDecoration.UNDERLINED), all.get(TextDecoration.STRIKETHROUGH));
    }

    /** Parcourt le texte en suivant le style hérité des parents, lettre visible par morceau de texte. */
    private static void walk(Component c, TextColor color, Map<TextDecoration, TextDecoration.State> inherited,
                             List<TextColor> seen, Map<TextDecoration, Boolean> all, boolean[] any) {
        TextColor own = c.color() != null ? c.color() : color;
        Map<TextDecoration, TextDecoration.State> deco = new EnumMap<>(inherited);
        for (TextDecoration d : TextDecoration.values()) {
            TextDecoration.State s = c.decoration(d);
            if (s != TextDecoration.State.NOT_SET) deco.put(d, s);
        }
        if (c instanceof TextComponent t && !t.content().isBlank()) {
            any[0] = true;
            if (own != null && (seen.isEmpty() || !seen.getLast().equals(own))) seen.add(own);
            for (TextDecoration d : TextDecoration.values()) {
                if (deco.getOrDefault(d, TextDecoration.State.NOT_SET) != TextDecoration.State.TRUE) all.put(d, false);
            }
        }
        for (Component child : c.children()) walk(child, own, deco, seen, all, any);
    }
}
