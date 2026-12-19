package fr.andariell.itemcustomizer.text;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Description écrite d'un bloc, une ligne par ligne, chacune derrière son numéro (« 3│ Forgée la nuit »). Le jeu ne sait pas
 * dessiner une marge à côté d'un champ : les numéros sont donc dans le texte, et retirés à la lecture. Ils disent aussi de
 * quelle ligne vient chaque texte, donc quels effets il garde, même si des lignes ont été ajoutées, retirées ou déplacées.
 */
public final class NumberedText {

    /** Caractère présent dans la police du jeu, et que personne n'écrit au clavier. */
    private static final String BAR = "│";
    private static final Pattern NUMBERED = Pattern.compile("\\s*(\\d{1,3})\\s*" + BAR + " ?(.*)");

    /** {@code from} : rang de la ligne d'avant dont ce texte vient, ou -1 pour une nouvelle ligne. */
    public record Line(int from, String text) {
    }

    private NumberedText() {
    }

    /** Ce qui se met devant une ligne : « 3│ ». */
    public static String number(int n) {
        return n + BAR + " ";
    }

    /** {@code first} : numéro de la première ligne. Sans ligne, celle à écrire est déjà numérotée. */
    public static String write(List<String> lines, int first) {
        StringBuilder out = new StringBuilder(number(first));
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out.append('\n').append(number(first + i));
            out.append(lines.get(i));
        }
        return out.toString();
    }

    /**
     * Relit un texte écrit par {@link #write} puis modifié. {@code count} : nombre de lignes d'avant. Une ligne sans numéro
     * est nouvelle, sauf si son numéro a seulement été effacé : il y a alors autant de lignes qu'avant (ou plus aucun
     * numéro), et personne d'autre ne vient de sa place. Un numéro que personne n'avait est celui d'une nouvelle ligne. Les
     * lignes vides ajoutées tout à la fin sont retirées.
     */
    public static List<Line> read(String typed, int first, int count) {
        List<Line> lines = new ArrayList<>();
        Set<Integer> known = new HashSet<>();
        BitSet bare = new BitSet(); // lignes sans numéro
        boolean numbered = false;
        for (String text : typed.split("\n", -1)) {
            Matcher m = NUMBERED.matcher(text);
            if (!m.matches()) {
                bare.set(lines.size());
                lines.add(new Line(-1, text));
                continue;
            }
            numbered = true;
            int from = Integer.parseInt(m.group(1)) - first;
            if (from < 0 || from >= count) from = -1;
            else known.add(from);
            lines.add(new Line(from, m.group(2)));
        }
        while (!lines.isEmpty() && lines.getLast().from() < 0 && lines.getLast().text().isBlank()) lines.removeLast();
        boolean byPlace = !numbered || lines.size() == count;
        for (int i = 0; byPlace && i < Math.min(lines.size(), count); i++) {
            if (bare.get(i) && !known.contains(i)) lines.set(i, new Line(i, lines.get(i).text()));
        }
        return lines;
    }
}
