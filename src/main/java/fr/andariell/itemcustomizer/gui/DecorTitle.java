package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.text.TextWidth;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Titre d'un menu décoré. L'image du décor est faite de caractères : le jeu dessine le titre avant les objets, elle passe donc
 * derrière eux. Ce qui est convenu avec le pack de ressources (voir README) :
 * <ul>
 * <li>la police « itemcustomizer:decor » ;</li>
 * <li>la traduction « itemcustomizer.decor.N », où N est le nombre de rangées du menu (3 à 6) : elle dessine l'image puis
 * ramène le curseur à son point de départ. Le pack choisit ainsi ses caractères sans que le plugin les connaisse.</li>
 * </ul>
 * Le texte vient ensuite, centré et sans gras, car le bandeau est étroit. Sa couleur dépend de l'image : elle est donnée avec le
 * pack, dans config.yml.
 */
final class DecorTitle {

    private static final Key FONT = Key.key("itemcustomizer", "decor");
    private static final String TRANSLATION = "itemcustomizer.decor.";
    /** Largeur du bandeau et distance entre le début du titre et le milieu du menu, en pixels d'interface. */
    static final int MAX_WIDTH = 126;
    private static final int CENTER = 80;
    /** Le rouge d'une suppression, lisible là où le titre est clair (bandeau sombre) ou foncé (bandeau clair). */
    private static final TextColor LIGHT_DANGER = TextColor.color(0xFF8A7A), DARK_DANGER = TextColor.color(0x9C1C12);

    private DecorTitle() {
    }

    static Component of(Component title, int rows, TextColor color) {
        String text = fit(PlainTextComponentSerializer.plainText().serialize(title));
        // fallback : si l'image de cette taille manque dans le pack, le titre reste un titre, sans nom de traduction devant.
        return Component.text()
                .append(Component.translatable(TRANSLATION + rows, "").font(FONT).color(NamedTextColor.WHITE))
                .append(shift(CENTER - width(text) / 2))
                .append(Component.text(text, dangerous(title) ? danger(color) : color))
                .build();
    }

    private static TextColor danger(TextColor color) {
        boolean light = 299 * color.red() + 587 * color.green() + 114 * color.blue() >= 128_000;
        return light ? LIGHT_DANGER : DARK_DANGER;
    }

    /** Titre écrit en rouge (suppression) : il le reste, dans un rouge lisible sur le bandeau. */
    private static boolean dangerous(Component title) {
        if (NamedTextColor.DARK_RED.equals(title.color()) || NamedTextColor.RED.equals(title.color())) return true;
        return title.children().stream().anyMatch(DecorTitle::dangerous);
    }

    /** Coupe un titre trop long pour le bandeau (identifiant de bibliothèque, surtout). */
    static String fit(String text) {
        if (width(text) <= MAX_WIDTH) return text;
        int end = text.length();
        while (end > 0 && width(text.substring(0, end) + "…") > MAX_WIDTH) end--;
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--; // pas la moitié d'un emoji
        return text.substring(0, end).stripTrailing() + "…";
    }

    /** Largeur visible, en pixels d'interface. */
    static int width(String text) {
        return Math.max(0, TextWidth.of(text, false) - 1);
    }

    /**
     * Décale de {@code pixels} avec des espaces ordinaires : 4 pixels, ou 5 en gras. Toute valeur à partir de 12 s'écrit
     * ainsi, et le bandeau en laisse toujours au moins 17.
     */
    static Component shift(int pixels) {
        int bold = pixels % 4, plain = (pixels - 5 * bold) / 4;
        return Component.text()
                .append(Component.text(" ".repeat(bold)).decorate(TextDecoration.BOLD))
                .append(Component.text(" ".repeat(plain)))
                .build();
    }
}
