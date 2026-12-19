package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Textes saisis en jeu pour le nom et la description (lore) d'un item : MiniMessage limité aux couleurs et à la mise
 * en forme, plus les codes « &amp; » que beaucoup de joueurs connaissent (&amp;c, &amp;l, &amp;#ff8800).
 */
public final class ItemText {

    /**
     * MiniMessage limité aux couleurs et à la mise en forme : sans ça, un nom pourrait contenir un
     * &lt;click:run_command&gt; (commande exécutée par celui qui clique), un &lt;hover&gt; ou un &lt;font&gt; qui
     * affiche les glyphes d'un pack de ressources. Une balise non autorisée reste du texte visible, sans effet.
     */
    private static final MiniMessage SAFE_MM = MiniMessage.builder()
            .tags(TagResolver.resolver(StandardTags.color(), StandardTags.decorations(), StandardTags.gradient(),
                    StandardTags.rainbow(), StandardTags.transition(), StandardTags.reset()))
            .build();

    private static final Map<Character, String> COLORS = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"), Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"), Map.entry('8', "dark_gray"), Map.entry('9', "blue"),
            Map.entry('a', "green"), Map.entry('b', "aqua"), Map.entry('c', "red"), Map.entry('d', "light_purple"),
            Map.entry('e', "yellow"), Map.entry('f', "white"));
    private static final Map<Character, String> STYLES = Map.of(
            'k', "obfuscated", 'l', "bold", 'm', "strikethrough", 'n', "underlined", 'o', "italic", 'r', "reset");

    /**
     * Lignes de description au plus, quelle que soit la config : 27 = 3 rangées de l'éditeur. Au-delà, l'infobulle
     * déborde de l'écran et l'item devient lourd à envoyer aux joueurs.
     */
    public static final int MAX_LORE_LINES = 27;

    private ItemText() {
    }

    /** Texte saisi -> composant prêt pour un nom ou une ligne de lore (sans l'italique ajouté par Minecraft). */
    public static Component parse(String raw) {
        return SAFE_MM.deserialize(legacyToMini(clean(raw == null ? "" : raw)))
                .decoration(TextDecoration.ITALIC, false);
    }

    /**
     * Texte saisi, en balises MiniMessage, pour un fichier lu par un autre plugin : codes « &amp; » convertis et
     * caractères invisibles retirés. Null s'il contient une balise qui agit (clic, survol, insertion) : contrairement
     * à {@link #parse}, l'autre plugin l'exécuterait.
     */
    public static String source(String raw) {
        String mini = legacyToMini(clean(raw == null ? "" : raw));
        return acts(MiniMessage.miniMessage().deserialize(mini)) ? null : mini;
    }

    private static boolean acts(Component c) {
        return c.clickEvent() != null || c.hoverEvent() != null || c.insertion() != null
                || c.children().stream().anyMatch(ItemText::acts);
    }

    /**
     * Retire les caractères de contrôle et les caractères invisibles de mise en forme (espace de largeur nulle,
     * marques de direction...) : ils servent surtout à imiter le nom d'un autre item ou à cacher du texte.
     */
    static String clean(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        raw.codePoints().forEach(cp -> {
            if (!Character.isISOControl(cp) && Character.getType(cp) != Character.FORMAT) out.appendCodePoint(cp);
        });
        return out.toString();
    }

    /**
     * Convertit les codes « &amp; » (et « § ») en balises MiniMessage. Comme dans Minecraft, une couleur annule la
     * mise en forme en cours (d'où le &lt;reset&gt; devant). Un « &amp; » qui n'est pas suivi d'un code est gardé tel
     * quel (« Pain &amp; beurre »). Un « § » suivi d'un code inconnu est retiré avec ce caractère : le client avale
     * toujours la paire, et un texte caché ne doit pas rester dans l'item.
     */
    static String legacyToMini(String s) {
        StringBuilder out = new StringBuilder(s.length() + 16);
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '&' || c == '§') {
                if (i + 1 < n) {
                    char code = Character.toLowerCase(s.charAt(i + 1));
                    if (code == '#' && i + 7 < n && isHex(s, i + 2, i + 8)) {
                        out.append("<reset><#").append(s, i + 2, i + 8).append('>');
                        i += 7;
                        continue;
                    }
                    String color = COLORS.get(code);
                    if (color != null) {
                        out.append("<reset><").append(color).append('>');
                        i++;
                        continue;
                    }
                    String style = STYLES.get(code);
                    if (style != null) {
                        out.append('<').append(style).append('>');
                        i++;
                        continue;
                    }
                }
                if (c == '§') {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private static boolean isHex(String s, int from, int to) {
        for (int i = from; i < to; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    /**
     * Reconstruction en MiniMessage d'un texte déjà enregistré (item venu d'ailleurs, ou renommé à l'enclume), pour
     * pouvoir le modifier. Seules les couleurs et la mise en forme sont reproduites, comme à la saisie.
     */
    public static String toMiniMessage(Component c) {
        return SAFE_MM.serialize(written(c).decoration(TextDecoration.ITALIC, TextDecoration.State.NOT_SET));
    }

    /** MiniMessage refuse un texte que le jeu traduit lui-même (nom d'objet, touche...) : il est remplacé par ses mots. */
    private static Component written(Component c) {
        List<Component> children = c.children().stream().map(ItemText::written).toList();
        return c instanceof TextComponent ? c.children(children)
                : Component.text(plain(c.children(List.of())), c.style()).children(children);
    }

    // ------------------------------------------------------------------ mesures

    public static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    /**
     * Vrai si une partie du texte a sa propre couleur. Minecraft ne colore alors pas le nom selon la rareté de
     * l'item : la couleur de rareté n'est qu'une couleur « par défaut ».
     */
    public static boolean hasColor(Component c) {
        if (c.color() != null) return true;
        for (Component child : c.children()) {
            if (hasColor(child)) return true;
        }
        return false;
    }

    public static boolean isBlank(Component line) {
        return plain(line).isBlank();
    }

    /** Caractères visibles (sans les codes couleur). */
    public static int visibleLength(Component c) {
        String s = plain(c);
        return s.codePointCount(0, s.length());
    }

    /**
     * Poids d'un texte une fois enregistré dans l'item, en caractères JSON. Ce n'est pas la taille exacte en octets
     * (le serveur l'enregistre autrement) mais elle lui est proportionnelle, ce qui suffit pour plafonner.
     */
    public static int weight(Component c) {
        return c == null ? 0 : GsonComponentSerializer.gson().serialize(c).length();
    }

    public static int weight(Component name, List<Component> lore) {
        int w = weight(name);
        for (Component line : lore) w += weight(line);
        return w;
    }

    // ------------------------------------------------------------------ lecture de l'item

    /** Copie modifiable de la description (vide si l'item n'en a pas). */
    public static List<Component> lore(ItemMeta meta) {
        List<Component> lore = meta == null ? null : meta.lore();
        return lore == null ? new ArrayList<>() : new ArrayList<>(lore);
    }

    /** Nom personnalisé de l'item, ou null s'il garde son nom d'origine. */
    public static Component name(ItemMeta meta) {
        return meta == null || !meta.hasDisplayName() ? null : meta.displayName();
    }
}
