package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Texte modifié sans voir ses balises : le champ ne montre que les mots, et un mot corrigé garde les effets du texte. Un
 * texte dont les effets changent en route (« rouge puis or ») ne peut pas être montré ainsi : il l'est avec ses balises. Une
 * balise écrite à la main est toujours acceptée, et remplace alors les effets d'avant.
 */
public final class HiddenStyle {

    private HiddenStyle() {
    }

    /** Ce que le champ montre pour ce texte ({@code source} : voir {@link TextSource}). Null s'il n'y a pas de texte. */
    public static String shown(String source, Component text) {
        if (text == null) return null;
        return style(source, text) != null ? ItemText.plain(text) : TextSource.editable(source, text);
    }

    /** Texte source à enregistrer quand {@code typed} est écrit à la place de {@code text} (null : il n'y en avait pas). */
    public static String typed(String source, Component text, String typed) {
        TextStyle style = text == null ? null : style(source, text);
        return style == null || typed.isBlank() || !bare(typed) ? typed : style.apply(typed);
    }

    /** Effets communs à tout le texte, ou null s'ils ne suffisent pas à le refaire à l'identique. */
    private static TextStyle style(String source, Component text) {
        String plain = ItemText.plain(text);
        if (plain.isBlank() || !bare(plain)) return null;
        TextStyle exact = TextStyle.read(source, plain);
        if (exact != null) return exact;
        // Balises ou codes & écrits à la main : on les relit, et on vérifie que le résultat est le même lettre par lettre.
        TextStyle guess = TextStyle.guess(text);
        List<Letter> wanted = letters(text);
        return wanted != null && wanted.equals(letters(ItemText.parse(guess.apply(plain)))) ? guess : null;
    }

    /** Écrit tel quel, ce texte s'affiche-t-il tel quel (ni balise, ni code &amp;) ? */
    private static boolean bare(String typed) {
        return ItemText.plain(ItemText.parse(typed)).equals(typed);
    }

    /** {@code color} : -1 = aucune, ou sans importance (espace). */
    private record Letter(int letter, int color, Set<TextDecoration> effects) {
    }

    /** Null si une partie n'est pas du texte ordinaire (traduit par le jeu, autre police...). */
    private static List<Letter> letters(Component text) {
        List<Letter> out = new ArrayList<>();
        return collect(text, null, EnumSet.noneOf(TextDecoration.class), out) ? out : null;
    }

    private static boolean collect(Component c, TextColor color, Set<TextDecoration> inherited, List<Letter> out) {
        if (!(c instanceof TextComponent t) || c.font() != null) return false;
        TextColor own = c.color() != null ? c.color() : color;
        Set<TextDecoration> effects = inherited.isEmpty() ? EnumSet.noneOf(TextDecoration.class) : EnumSet.copyOf(inherited);
        for (TextDecoration d : TextDecoration.values()) {
            TextDecoration.State state = c.decoration(d);
            if (state == TextDecoration.State.TRUE) effects.add(d);
            else if (state == TextDecoration.State.FALSE) effects.remove(d);
        }
        t.content().codePoints().forEach(letter -> out.add(new Letter(letter,
                own == null || Character.isWhitespace(letter) ? -1 : own.value(), effects)));
        for (Component child : c.children()) {
            if (!collect(child, own, effects, out)) return false;
        }
        return true;
    }
}
