package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Rarities;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextStyle;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.UnaryOperator;

/**
 * Style du nom ou d'une ligne de description, sans balises à écrire : couleur unie, dégradé (tout prêt ou à ses
 * couleurs), gras, italique, souligné, barré. Le texte ne change pas ; seule sa mise en forme est remplacée.
 */
final class TextStyleMenu extends ButtonMenu {

    /** Le texte à mettre en forme, où qu'il soit (item édité, recette de boisson...). */
    interface Subject {
        boolean available();

        void explainGone();

        ItemStack preview();

        /** Mise en forme actuelle, ou null s'il n'y a rien à mettre en forme (texte retiré, ligne vide). */
        TextEditor.Styled style();

        String plain();

        /** Couleur qu'a le texte quand il n'en a pas à lui : sans elle, un aperçu prendrait le gris du menu. */
        TextColor base();

        /** {@code change} : le nouveau style à partir de l'actuel. */
        boolean apply(UnaryOperator<TextStyle> change);

        /** Couleur normale du texte, une fois retiré tout ce qui la change. */
        default TextColor normal() {
            return base();
        }

        /** Comme {@link #apply}, quand le nouveau style est sans couleur : le texte reprend {@link #normal}. */
        default boolean applyPlain(UnaryOperator<TextStyle> change) {
            return apply(change);
        }

        Runnable back();

        /** Les autres lignes de la même description, pour passer de l'une à l'autre ; null : ce texte est seul. */
        default Lines lines() {
            return null;
        }

        /** Palier de rareté dont le texte peut prendre les couleurs, ou null. */
        default Rarities.Tier tier() {
            return null;
        }

        /** Ouvre le choix d'un palier, si ce texte peut en suivre un mais que l'item n'en a pas encore ; sinon null. */
        default Runnable chooseTier() {
            return null;
        }

        /** Donne au texte les couleurs de {@link #tier}. */
        default void matchTier() {
        }
    }

    /**
     * @param lore    toute la description
     * @param styled  rangs des lignes qu'on peut mettre en forme
     * @param current rang de celle qu'on règle, ou {@link #ALL}
     * @param go      passe à une autre, ou à toutes
     */
    record Lines(List<Component> lore, List<Integer> styled, int current, IntConsumer go) {
    }

    /** Ce qui se règle, à la place d'un rang de ligne : le nom, ou toutes les lignes à la fois. */
    static final int NAME = -1, ALL = -2;

    /** {@code onBack} : rouvre le menu d'où l'on vient. */
    static TextStyleMenu name(ItemCustomizerPlugin plugin, EditTarget target, Runnable onBack) {
        return item(plugin, target, NAME, line -> onBack.run());
    }

    /**
     * Nom, ligne de description ou toutes les lignes de l'item édité. {@code onBack} rouvre le menu d'où l'on vient ; il
     * reçoit ce qui était réglé, puisqu'on peut passer d'une ligne à l'autre.
     */
    static TextStyleMenu item(ItemCustomizerPlugin plugin, EditTarget target, int line, IntConsumer onBack) {
        return new TextStyleMenu(plugin, target.player(), line == NAME ? "Style du nom"
                : line == ALL ? "Style de toutes les lignes" : "Style de la ligne " + (line + 1), line == NAME, new Subject() {
            /** Le texte montré en aperçu : pour toutes les lignes, la première. */
            private int shown() {
                if (line != ALL) return line;
                List<Integer> own = TextEditor.ownLines(target.current());
                return own.isEmpty() ? Integer.MAX_VALUE : own.getFirst();
            }

            @Override
            public boolean available() {
                return target.current() != null;
            }

            @Override
            public void explainGone() {
                plugin.editor().itemChanged(target.player());
            }

            @Override
            public ItemStack preview() {
                return target.current().asOne();
            }

            @Override
            public TextEditor.Styled style() {
                return TextEditor.style(target.current(), shown());
            }

            @Override
            public String plain() {
                ItemMeta meta = target.current().getItemMeta();
                return ItemText.plain(line == NAME ? ItemText.name(meta) : ItemText.lore(meta).get(shown()));
            }

            @Override
            public TextColor base() {
                return line == NAME ? nameColor(target.current()) : NamedTextColor.DARK_PURPLE;
            }

            @Override
            public TextColor normal() {
                if (line != NAME) return base();
                ItemStack item = target.current().clone();
                item.resetData(DataComponentTypes.RARITY);
                return nameColor(item);
            }

            @Override
            public boolean applyPlain(UnaryOperator<TextStyle> change) {
                return line == NAME ? plugin.texts().setPlainStyle(target, line, change.apply(style().style())) : apply(change);
            }

            @Override
            public boolean apply(UnaryOperator<TextStyle> change) {
                return line == ALL ? plugin.texts().setStyles(target, change)
                        : plugin.texts().setStyle(target, line, change.apply(style().style()));
            }

            @Override
            public Lines lines() {
                ItemStack item = target.current();
                return line == NAME ? null : new Lines(ItemText.lore(item.getItemMeta()), TextEditor.ownLines(item), line,
                        other -> item(plugin, target, other, onBack).open());
            }

            @Override
            public Runnable back() {
                return () -> onBack.accept(line);
            }

            @Override
            public Rarities.Tier tier() {
                return line == NAME ? Rarities.find(plugin.rarities(), TextEditor.rarity(target.current())) : null;
            }

            @Override
            public Runnable chooseTier() {
                return line != NAME || tier() != null || plugin.rarities().isEmpty() ? null
                        : () -> RarityMenu.open(plugin, target, () -> item(plugin, target, line, onBack).open());
            }

            @Override
            public void matchTier() {
                Rarities.Tier tier = tier();
                if (tier != null) plugin.texts().matchName(target, tier);
            }
        });
    }

    private static final int SOLID = 10, FROM = 12, TO = 13, TIER = 14, NO_COLOR = 16, RESET = 25, INFO = 49;
    /** Lignes de la description, autour de l'aperçu. Les flèches et « Toutes les lignes » sont en bas. */
    private static final int[] TABS = {0, 1, 2, 3, 5, 6, 7, 8};
    private static final int PREVIOUS = 48, NEXT = 50, EVERY = 51;
    private static final int[] DECO_SLOTS = {19, 20, 21, 22};
    private static final TextDecoration[] DECOS = {TextDecoration.BOLD, TextDecoration.ITALIC,
            TextDecoration.UNDERLINED, TextDecoration.STRIKETHROUGH};
    private static final int[] PRESET_SLOTS = {28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private record Preset(String name, Material icon, List<TextColor> colors) {
        Preset(String name, Material icon, String... hex) {
            this(name, icon, toColors(hex));
        }

        private static List<TextColor> toColors(String... hex) {
            List<TextColor> l = new ArrayList<>();
            for (String h : hex) l.add(TextColor.fromHexString(h));
            return l;
        }
    }

    private static final List<Preset> PRESETS = List.of(
            new Preset("Feu", Material.BLAZE_POWDER, "#ff4500", "#ffd700"),
            new Preset("Or", Material.GOLD_INGOT, "#ffe259", "#ffa751"),
            new Preset("Océan", Material.HEART_OF_THE_SEA, "#00c6ff", "#0072ff"),
            new Preset("Glace", Material.PACKED_ICE, "#e0f7ff", "#74b9ff"),
            new Preset("Nature", Material.OAK_SAPLING, "#a8e063", "#56ab2f"),
            new Preset("Émeraude", Material.EMERALD, "#50c878", "#00796b"),
            new Preset("Améthyste", Material.AMETHYST_SHARD, "#e0aaff", "#7b2cbf"),
            new Preset("Galaxie", Material.END_CRYSTAL, "#ff4fd8", "#7b2bff"),
            new Preset("Sang", Material.REDSTONE, "#ff0844", "#8b0000"),
            new Preset("Crépuscule", Material.ORANGE_TULIP, "#ff512f", "#dd2476"),
            new Preset("Néon", Material.GLOW_INK_SAC, "#00ff87", "#60efff"),
            new Preset("Aurore", Material.PINK_TULIP, "#ff9a9e", "#a18cd1"),
            new Preset("Ombre", Material.COAL, "#d7d2cc", "#304352"),
            new Preset("Arc-en-ciel", Material.NETHER_STAR, "#ff0000", "#ff8000", "#ffff00", "#00ff00", "#0080ff", "#8000ff"));

    private final Subject subject;
    private final String title;
    /** Le nom (blanc par défaut, ou la couleur que Minecraft donne à cet objet) ou une ligne de description (violet par défaut). */
    private final boolean name;

    TextStyleMenu(ItemCustomizerPlugin plugin, Player player, String title, boolean name, Subject subject) {
        super(plugin, player, "<dark_aqua><bold>" + title);
        this.title = title;
        this.name = name;
        this.subject = subject;
    }

    @Override
    protected boolean available() {
        return subject.available();
    }

    @Override
    protected void explainGone() {
        subject.explainGone();
    }

    @Override
    protected ItemStack preview() {
        return subject.preview();
    }

    @Override
    protected Runnable onBack() {
        return subject.back();
    }

    private static Color bukkit(TextColor c) {
        return Color.fromRGB(c.value());
    }

    private static TextColor adventure(Color c) {
        return TextColor.color(c.asRGB());
    }

    @Override
    protected void draw() {
        Lines lines = subject.lines();
        if (lines != null) drawLines(lines);
        TextEditor.Styled styled = subject.style();
        if (styled == null) {
            // Nom retiré ou ligne vidée entre-temps : rien à mettre en forme, retour au menu du texte.
            button(22, Icons.of(Material.BARRIER, "<red><bold>Rien à mettre en forme",
                    name ? "<gray>Donne d'abord un nom." : "<gray>Cette ligne est vide ou a disparu.",
                    "", "<yellow>Clic : retour"), c -> subject.back().run());
            return;
        }
        // Toutes les lignes à la fois : ce que l'aperçu (la première) a déjà peut manquer aux autres.
        boolean several = lines != null && lines.current() == ALL;
        TextStyle style = styled.style();
        String plain = subject.plain();
        List<TextColor> colors = style.colors();
        TextColor base = subject.base(), normal = subject.normal();
        boolean bare = colors.isEmpty() && base.equals(normal);

        // Couleur unie
        List<String> solidLore = new ArrayList<>(List.of(
                "<gray>Actuelle : " + describe(colors), "", "<yellow>Clic : choisir dans la palette"));
        ItemStack solid = colors.size() == 1
                ? ColorMenu.swatch(bukkit(colors.getFirst()), "<white><bold>Couleur unie", solidLore)
                : Icons.of(Material.WHITE_DYE, "<white><bold>Couleur unie", solidLore);
        button(SOLID, solid, c -> pickColor("<dark_aqua><bold>Couleur du texte",
                colors.size() == 1 ? bukkit(colors.getFirst()) : null, false,
                chosen -> apply(s -> s.withColors(List.of(adventure(chosen))))));

        // Dégradé à ses couleurs : début et fin, chacun réglé à part (l'aperçu se met à jour entre les deux).
        TextColor from = colors.isEmpty() ? TextColor.color(0xFFFFFF) : colors.getFirst();
        TextColor to = colors.size() > 1 ? colors.getLast() : from;
        button(FROM, ColorMenu.swatch(bukkit(from), "<white><bold>Dégradé : début", List.of(
                "<gray>Couleur de la première lettre.", "<" + TextStyle.hex(from) + ">■ <white>" + TextStyle.hex(from), "",
                "<yellow>Clic : choisir dans la palette")), c -> pickColor("<dark_aqua><bold>Début du dégradé",
                bukkit(from), false, chosen -> apply(s -> s.withColors(gradient(adventure(chosen), to)))));
        button(TO, ColorMenu.swatch(bukkit(to), "<white><bold>Dégradé : fin", List.of(
                "<gray>Couleur de la dernière lettre.", "<" + TextStyle.hex(to) + ">■ <white>" + TextStyle.hex(to), "",
                "<yellow>Clic : choisir dans la palette")), c -> pickColor("<dark_aqua><bold>Fin du dégradé",
                bukkit(to), false, chosen -> apply(s -> s.withColors(gradient(from, adventure(chosen))))));

        Rarities.Tier tier = subject.tier();
        boolean matchesTier = false;
        if (tier != null && tier.colorsName()) {
            Component matched = ItemText.parse(tier.style() + Msg.escape(plain));
            boolean active = TextStyle.guess(matched).equals(style);
            matchesTier = active;
            button(TIER, Icons.glow(Icons.of(Material.NETHER_STAR, Msg.item("<white><bold>Assortir à la rareté"), List.of(
                    Msg.item("<gray>Les couleurs du palier ").append(ItemText.parse(tier.name())).append(Msg.item("<gray>.")),
                    Component.empty(),
                    Msg.item("<gray>Aperçu :"),
                    matched.colorIfAbsent(tier.rarity() != null ? tier.rarity().color() : base),
                    Component.empty(),
                    Msg.item(active ? "<green>Actuel" : "<yellow>Clic : appliquer au nom"))), active), active ? null : c -> {
                subject.matchTier();
                refresh();
            });
        } else if (subject.chooseTier() != null) {
            // Sans cette case, rien ne dirait ici que la rareté existe.
            button(TIER, Icons.of(Material.NETHER_STAR, "<white><bold>Assortir à la rareté",
                    "<gray>Cet item n'a pas encore de rareté.",
                    "<gray>Choisis un palier (il ajoute sa phrase",
                    "<gray>à la description), puis reviens ici",
                    "<gray>pour donner ses couleurs au nom.",
                    "",
                    "<yellow>Clic : choisir une rareté"), c -> {
                Runnable choose = subject.chooseTier();
                if (choose != null) choose.run();
                else refresh();
            });
        }

        button(NO_COLOR, Icons.of(Material.GLASS_BOTTLE, Msg.item("<white><bold>Sans couleur"), List.of(
                Msg.item(name ? "<gray>Blanc, ou la couleur que Minecraft" : "<gray>Couleur par défaut de Minecraft"),
                Msg.item(name ? "<gray>donne à cet objet." : "<gray>(violet) pour la description."),
                Component.empty(),
                Msg.item("<gray>Aperçu :"),
                preview(style.withColors(List.of()), plain, normal),
                Component.empty(),
                Msg.item(bare && !several ? "<green>Actuel" : "<yellow>Clic : retirer la couleur"))),
                bare && !several ? null : c -> applyPlain(s -> s.withColors(List.of())));

        for (int i = 0; i < DECOS.length; i++) {
            TextDecoration d = DECOS[i];
            boolean on = style.has(d);
            // Toujours l'effet lui-même (pas le résultat du clic, qui le montrait sans l'effet quand il était actif),
            // sur une ligne à part pour garder les vraies couleurs du texte.
            Component sample = preview(style.with(d, true), plain, base);
            button(DECO_SLOTS[i], Icons.glow(Icons.of(decoIcon(d), Msg.item("<white><bold>" + decoName(d)), List.of(
                    Msg.item("<gray>Actuel : " + Icons.onOff(on)),
                    Component.empty(),
                    Msg.item("<gray>Avec cet effet :"),
                    sample,
                    Component.empty(),
                    Msg.item("<yellow>Clic : " + (on ? "désactiver" : "activer")))), on), c -> apply(s -> s.with(d, !on)));
        }

        boolean styledAtAll = !style.equals(TextStyle.NONE) || !bare || several;
        button(RESET, Icons.of(Material.BUCKET, Msg.item("<white><bold>Texte brut"), List.of(
                Msg.item("<gray>Retire couleur et mise en forme."),
                Component.empty(),
                Msg.item("<gray>Aperçu :"),
                preview(TextStyle.NONE, plain, normal),
                Component.empty(),
                Msg.item(styledAtAll ? "<yellow>Clic : tout retirer" : "<green>Actuel"))),
                styledAtAll ? c -> applyPlain(s -> TextStyle.NONE) : null);

        for (int i = 0; i < PRESETS.size() && i < PRESET_SLOTS.length; i++) {
            Preset p = PRESETS.get(i);
            boolean active = p.colors().equals(colors);
            TextStyle next = style.withColors(p.colors());
            ItemStack icon = Icons.of(p.icon(), ItemText.parse(new TextStyle(p.colors(), true, false, false, false)
                    .apply(p.name())), List.of(
                    Msg.item("<gray>Aperçu :"),
                    preview(next, plain, base),
                    Component.empty(),
                    Msg.item(active && !several ? "<green>Dégradé actuel" : "<yellow>Clic : appliquer")));
            button(PRESET_SLOTS[i], Icons.glow(icon, active), active && !several ? null : c -> apply(s -> s.withColors(p.colors())));
        }

        List<String> info = new ArrayList<>(List.of(
                "<gray>Le texte ne change pas : seule sa",
                "<gray>mise en forme est réglée ici. Pour",
                "<gray>changer le texte : menu précédent."));
        if (several) info.addAll(List.of("", "<gray>L'aperçu montre la première ligne ; chaque", "<gray>clic règle les "
                + lines.styled().size() + " lignes."));
        else if (lines != null && lines.styled().size() > 1) info.addAll(List.of("",
                "<gray>Autre ligne : les papiers numérotés en haut,", "<gray>ou les flèches à côté de ce livre."));
        if (!styled.exact() && !matchesTier) {
            info.addAll(List.of("", "<gold>Ce texte a été mis en forme à la main",
                    "<gold>(balises, codes &, charte de rareté) :",
                    "<gold>le régler ici remplace cette forme."));
        }
        button(INFO, Icons.of(Material.BOOK, "<gold><bold>" + title, info), null);
    }

    /** Un papier numéroté par ligne, en haut, et les flèches : on règle toute la description sans quitter ce menu. */
    private void drawLines(Lines lines) {
        List<Integer> all = lines.styled();
        int current = lines.current();
        if (all.size() < 2 && all.contains(current)) return; // pas d'autre ligne
        int before = 0; // lignes avant celle qu'on règle
        while (before < all.size() && all.get(before) < current) before++;
        int first = Math.clamp(before - TABS.length / 2, 0, Math.max(0, all.size() - TABS.length));
        for (int i = 0; i < TABS.length && first + i < all.size(); i++) {
            int line = all.get(first + i);
            button(TABS[i], Icons.glow(lineIcon(Material.PAPER, lines, line, "Ligne " + (line + 1)), line == current),
                    line == current ? null : c -> lines.go().accept(line));
        }
        if (before > 0) {
            int line = all.get(before - 1);
            button(PREVIOUS, lineIcon(Material.ARROW, lines, line, "« Ligne précédente"), c -> lines.go().accept(line));
        }
        int after = all.contains(current) ? before + 1 : before;
        if (current != ALL && after < all.size()) {
            int line = all.get(after);
            button(NEXT, lineIcon(Material.ARROW, lines, line, "Ligne suivante »"), c -> lines.go().accept(line));
        }
        boolean every = current == ALL;
        if (!all.isEmpty()) button(EVERY, Icons.glow(Icons.of(Material.BOOKSHELF, "<white><bold>Toutes les lignes",
                "<gray>Règle les " + all.size() + " lignes d'un coup : une", "<gray>couleur, un dégradé, le gras...", "",
                every ? "<yellow>Clic : revenir à une seule ligne" : "<yellow>Clic : régler toutes les lignes"), every),
                c -> lines.go().accept(every ? all.getFirst() : ALL));
    }

    private static ItemStack lineIcon(Material icon, Lines lines, int line, String title) {
        return Icons.numbered(Icons.of(icon, Msg.item("<white><bold>" + title), List.of(
                lines.lore().get(line).colorIfAbsent(NamedTextColor.DARK_PURPLE),
                Component.empty(),
                Msg.item(line == lines.current() ? "<green>Réglée en ce moment" : "<yellow>Clic : régler cette ligne"))), line + 1);
    }

    /** Le texte avec ce style, tel qu'il s'affichera sur l'item ({@code base} : couleur quand il n'en a pas). */
    private static Component preview(TextStyle style, String plain, TextColor base) {
        return ItemText.parse(style.apply(plain)).colorIfAbsent(base);
    }

    /**
     * Couleur que Minecraft donne à un nom sans couleur : celle de la rareté, un cran plus haut si l'item est
     * enchanté (règle du jeu).
     */
    static TextColor nameColor(ItemStack item) {
        ItemRarity r = item.getData(DataComponentTypes.RARITY);
        if (r == null) r = ItemRarity.COMMON;
        if (!item.getEnchantments().isEmpty()) {
            r = switch (r) {
                case COMMON, UNCOMMON -> ItemRarity.RARE;
                case RARE, EPIC -> ItemRarity.EPIC;
            };
        }
        return r.color();
    }

    /** Deux couleurs identiques ne font pas un dégradé : c'est une couleur unie. */
    private static List<TextColor> gradient(TextColor from, TextColor to) {
        return from.equals(to) ? List.of(from) : List.of(from, to);
    }

    private boolean apply(UnaryOperator<TextStyle> change) {
        boolean ok = subject.apply(change);
        refresh();
        return ok;
    }

    private void applyPlain(UnaryOperator<TextStyle> change) {
        subject.applyPlain(change);
        refresh();
    }

    private static String describe(List<TextColor> colors) {
        if (colors.isEmpty()) return "<dark_gray>aucune";
        if (colors.size() == 1) return "<" + TextStyle.hex(colors.getFirst()) + ">■ <white>" + TextStyle.hex(colors.getFirst());
        return "<white>dégradé de " + colors.size() + " couleurs";
    }

    private static Material decoIcon(TextDecoration d) {
        return switch (d) {
            case BOLD -> Material.ANVIL;
            case ITALIC -> Material.FEATHER;
            case UNDERLINED -> Material.STRING;
            case STRIKETHROUGH -> Material.SHEARS;
            case OBFUSCATED -> Material.ENDER_EYE;
        };
    }

    private static String decoName(TextDecoration d) {
        return switch (d) {
            case BOLD -> "Gras";
            case ITALIC -> "Italique";
            case UNDERLINED -> "Souligné";
            case STRIKETHROUGH -> "Barré";
            case OBFUSCATED -> "Brouillé";
        };
    }
}
