package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.library.ItemLibrary;
import io.papermc.paper.plugin.configuration.PluginMeta;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.awt.GraphicsEnvironment;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Signature du plugin dans la console, une fois le serveur prêt : nom, version, auteur, et l'état de chaque partie
 * (ce qui est chargé, ce qui manque). Elle remplace les lignes que chaque partie écrivait de son côté.
 */
final class StartupBanner {

    /** Couleur d'une valeur : normale, qui marche, à regarder, en panne, sans objet. */
    enum Tone {
        PLAIN(NamedTextColor.WHITE), OK(NamedTextColor.GREEN), WARN(NamedTextColor.YELLOW), BAD(NamedTextColor.RED),
        OFF(NamedTextColor.DARK_GRAY);

        private final NamedTextColor color;

        Tone(NamedTextColor color) {
            this.color = color;
        }
    }

    record Row(String label, String value, Tone tone) {
    }

    /** Traits du cadre. Ceux du logo et de {@link #LINES} existent aussi dans les consoles Windows (pages 437 et 850). */
    record Frame(char topLeft, char topRight, char left, char right, char bottomLeft, char bottomRight, char across,
                 char down, List<String> logo, String dot) {

        static final Frame LINES = new Frame('┌', '┐', '├', '┤', '└', '┘', '─', '│', List.of(
                "█ ▀▀▀▀▀ ▀▀▀▀▀ █▀▀█▀▀▄",
                "█   █   ▀▀▀▀  █  █  █",
                "▀   ▀   ▀▀▀▀▀ ▀  ▀  ▀",
                "",
                "▄▀▀▀▀ █   █ ▄▀▀▀▀ ▀▀▀▀▀ ▄▀▀▀▄ █▀▀█▀▀▄ █ ▀▀▀█▀ ▀▀▀▀▀ ▀▀▀▀▄",
                "█     █   █  ▀▀▀▄   █   █   █ █  █  █ █  ▄▀   ▀▀▀▀  █▀▀█",
                " ▀▀▀▀  ▀▀▀  ▀▀▀▀    ▀    ▀▀▀  ▀  ▀  ▀ ▀ ▀▀▀▀▀ ▀▀▀▀▀ ▀   ▀"), "·");
        /**
         * Caractères ordinaires, pour deux cas : une console qui ne connaît pas les traits (elle afficherait des points
         * d'interrogation), et la fenêtre de Paper, dont la police leur donne une autre largeur qu'aux lettres.
         */
        static final Frame PLAIN = new Frame('+', '+', '+', '+', '+', '+', '-', '|', List.of(
                "# ##### ##### ######",
                "#             #  #  #",
                "#   #   ####  #  #  #",
                "#   #         #  #  #",
                "#   #   ##### #  #  #",
                "",
                " #### #   #  #### #####  ###  ######  # ##### ##### ####",
                "#     #   # #           #   # #  #  # #    #            #",
                "#     #   #  ###    #   #   # #  #  # #   #   ####  ####",
                "#     #   #     #   #   #   # #  #  # #  #          #  #",
                " ####  ###  ####    #    ###  #  #  # # ##### ##### #   #"), "-");

        static Frame forConsole(String charset, boolean window) {
            if (window) return PLAIN;
            try {
                String drawn = "┌┐├┤└┘─│·" + String.join("", LINES.logo);
                return charset == null || Charset.forName(charset).newEncoder().canEncode(drawn) ? LINES : PLAIN;
            } catch (IllegalArgumentException | UnsupportedOperationException e) {
                return PLAIN; // encodage inconnu de Java, ou qui ne sait que lire
            }
        }
    }

    /** Bleus du logo, de haut en bas de chaque mot (façon néon) ; le dernier est aussi celui du cadre. */
    private static final List<TextColor> NEON = List.of(
            TextColor.color(0xB4FBFF), TextColor.color(0x22E6FF), TextColor.color(0x0099D8));
    private static final String MARGIN = "   ";
    private static final int GAP = 3;

    private StartupBanner() {
    }

    /** À appeler une fois tous les plugins démarrés : la commande affichée et les intégrations sont alors sûres. */
    static void print(ItemCustomizerPlugin plugin) {
        PluginMeta meta = plugin.getPluginMeta();
        Frame frame = Frame.forConsole(System.getProperty("stdout.encoding"), hasWindow());
        // Par la console et non par le logger : « [ItemCustomizer] » devant chaque ligne élargirait le cadre pour rien.
        draw(frame, meta.getVersion(), String.join(", ", meta.getAuthors()), meta.getWebsite(), rows(plugin))
                .forEach(Bukkit.getConsoleSender()::sendMessage);
    }

    /** La fenêtre de Paper est-elle ouverte ? C'est le cas sans « --nogui », par exemple lancé par un double-clic. */
    private static boolean hasWindow() {
        try {
            return !GraphicsEnvironment.isHeadless() && java.awt.Frame.getFrames().length > 0;
        } catch (LinkageError e) {
            return false; // Java installé sans interface graphique
        }
    }

    /** Les mêmes informations en une ligne, pour /ic reload. */
    static String summary(ItemCustomizerPlugin plugin) {
        return rows(plugin).stream().map(r -> r.label() + " : " + r.value()).collect(Collectors.joining(" ; "));
    }

    private static List<Row> rows(ItemCustomizerPlugin plugin) {
        List<Row> rows = new ArrayList<>();
        ItemLibrary library = plugin.library().library();
        int unreadable = library.unreadable();
        rows.add(library.isBroken()
                ? new Row("Bibliothèque", "fichier illisible, lecture seule", Tone.BAD)
                : new Row("Bibliothèque", count(library.ids().size(), "item")
                        + (unreadable > 0 ? ", " + count(unreadable, "illisible") : ""),
                        unreadable > 0 ? Tone.WARN : Tone.PLAIN));
        int tabs = plugin.catalog().tabs().size();
        int items = plugin.catalog().tabs().stream().mapToInt(t -> t.items().size()).sum();
        rows.add(new Row("Créer un objet", count(items, "item") + " en " + count(tabs, "onglet"),
                items == 0 ? Tone.WARN : Tone.PLAIN));
        int tiers = plugin.rarities().size();
        rows.add(new Row("Raretés", count(tiers, "palier"), tiers == 0 ? Tone.WARN : Tone.PLAIN));
        rows.add(plugin.actions().store().available()
                ? new Row("Pouvoirs des items", "actifs", Tone.OK)
                : new Row("Pouvoirs des items", "désactivés, clé illisible", Tone.BAD));
        rows.add(integration("TheBrewingProject", plugin.integrations().connected("TheBrewingProject")));
        if (plugin.integrations().brewingOffered()) {
            rows.add(integration("BreweryRecipes", plugin.integrations().papers() != null));
        }
        Settings.Pack pack = plugin.settings().pack();
        if (pack != null) {
            String who = pack.frames().isEmpty() ? "proposé à l'équipe" : pack.required() ? "obligatoire" : "proposé à tous";
            String frames = pack.frames().isEmpty() ? "" : ", " + pack.frames().size() + " cadre(s)";
            rows.add(new Row("Pack de ressources", who + frames, Tone.OK));
        }
        rows.add(new Row("Commande", plugin.msg().command(), Tone.PLAIN));
        return rows;
    }

    private static Row integration(String name, boolean connected) {
        Plugin other = Bukkit.getPluginManager().getPlugin(name);
        if (other == null) return new Row(name, "non installé (facultatif)", Tone.OFF);
        return connected
                ? new Row(name, "connecté, v" + other.getPluginMeta().getVersion(), Tone.OK)
                : new Row(name, "installé mais non connecté", Tone.BAD);
    }

    /** « 1 item », « 3 items » ; en français, zéro reste au singulier. */
    static String count(int n, String noun) {
        return n + " " + noun + (n > 1 ? "s" : "");
    }

    static List<Component> draw(Frame f, String version, String authors, String website, List<Row> rows) {
        List<Component> head = new ArrayList<>();
        head.add(Component.empty());
        int height = f.logo().indexOf(""); // les deux mots ont la même hauteur, séparés par une ligne vide
        for (int i = 0; i < f.logo().size(); i++) {
            int row = i % (height + 1); // le dégradé recommence à chaque mot
            head.add(Component.text(f.logo().get(i), NEON.get(Math.min(row * NEON.size() / height, NEON.size() - 1))));
        }
        head.add(Component.empty());
        head.add(Component.text("Version " + version, NamedTextColor.WHITE)
                .append(Component.text(authors.isEmpty() ? "" : " " + f.dot() + " par " + authors, NamedTextColor.GRAY)));
        if (website != null && !website.isBlank()) head.add(Component.text(website, NamedTextColor.DARK_GRAY));
        head.add(Component.empty());

        int labels = rows.stream().mapToInt(r -> r.label().length()).max().orElse(0) + GAP;
        List<Component> body = rows.stream().<Component>map(r -> Component.text(
                        r.label() + " ".repeat(labels - r.label().length()), NamedTextColor.GRAY)
                .append(Component.text(r.value(), r.tone().color))).toList();

        // Largeur calculée sur la ligne la plus longue : le cadre reste fermé quelles que soient les valeurs.
        int width = Stream.concat(head.stream(), body.stream()).mapToInt(StartupBanner::length).max()
                .orElse(0) + 2 * MARGIN.length();
        List<Component> out = new ArrayList<>();
        out.add(rule(f.topLeft(), f.across(), f.topRight(), width));
        head.forEach(line -> out.add(side(f, line, width)));
        out.add(rule(f.left(), f.across(), f.right(), width));
        body.forEach(line -> out.add(side(f, line, width)));
        out.add(rule(f.bottomLeft(), f.across(), f.bottomRight(), width));
        return out;
    }

    private static Component rule(char start, char across, char end, int width) {
        return Component.text(start + String.valueOf(across).repeat(width) + end, NEON.getLast());
    }

    private static Component side(Frame f, Component line, int width) {
        Component edge = Component.text(f.down(), NEON.getLast());
        String fill = " ".repeat(width - MARGIN.length() - length(line));
        return Component.empty().append(edge).append(Component.text(MARGIN)).append(line).append(Component.text(fill))
                .append(edge);
    }

    private static int length(Component line) {
        return plain(line).length();
    }

    static String plain(Component line) {
        return PlainTextComponentSerializer.plainText().serialize(line);
    }
}
