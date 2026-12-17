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

        boolean apply(TextStyle style);

        /** Couleur normale du texte, une fois retiré tout ce qui la change. */
        default TextColor normal() {
            return base();
        }

        /** Applique {@code style}, sans couleur : le texte reprend {@link #normal}. */
        default boolean applyPlain(TextStyle style) {
            return apply(style);
        }

        Runnable back();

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

    /** Nom ({@code line} = -1) ou ligne de description de l'item édité. */
    static TextStyleMenu item(ItemCustomizerPlugin plugin, EditTarget target, int line) {
        return item(plugin, target, line, () -> new TextMenu(plugin, target).open());
    }

    /** {@code onBack} : rouvre le menu d'où l'on vient. */
    static TextStyleMenu item(ItemCustomizerPlugin plugin, EditTarget target, int line, Runnable onBack) {
        return new TextStyleMenu(plugin, target.player(), line < 0 ? "Style du nom" : "Style de la ligne " + (line + 1),
                line < 0, new Subject() {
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
                return TextEditor.style(target.current(), line);
            }

            @Override
            public String plain() {
                ItemMeta meta = target.current().getItemMeta();
                return ItemText.plain(line < 0 ? ItemText.name(meta) : ItemText.lore(meta).get(line));
            }

            @Override
            public TextColor base() {
                return line < 0 ? nameColor(target.current()) : NamedTextColor.DARK_PURPLE;
            }

            @Override
            public TextColor normal() {
                if (line >= 0) return base();
                ItemStack item = target.current().clone();
                item.resetData(DataComponentTypes.RARITY);
                return nameColor(item);
            }

            @Override
            public boolean applyPlain(TextStyle style) {
                return plugin.texts().setPlainStyle(target, line, style);
            }

            @Override
            public boolean apply(TextStyle style) {
                return plugin.texts().setStyle(target, line, style);
            }

            @Override
            public Runnable back() {
                return onBack;
            }

            @Override
            public Rarities.Tier tier() {
                return line < 0 ? Rarities.find(plugin.rarities(), TextEditor.rarity(target.current())) : null;
            }

            @Override
            public Runnable chooseTier() {
                return line >= 0 || tier() != null || plugin.rarities().isEmpty() ? null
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
        TextEditor.Styled styled = subject.style();
        if (styled == null) {
            // Nom retiré ou ligne vidée entre-temps : rien à mettre en forme, retour au menu du texte.
            button(22, Icons.of(Material.BARRIER, "<red><bold>Rien à mettre en forme",
                    name ? "<gray>Donne d'abord un nom." : "<gray>Cette ligne est vide ou a disparu.",
                    "", "<yellow>Clic : retour"), c -> subject.back().run());
            return;
        }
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
                chosen -> apply(style.withColors(List.of(adventure(chosen))))));

        // Dégradé à ses couleurs : début et fin, chacun réglé à part (l'aperçu se met à jour entre les deux).
        TextColor from = colors.isEmpty() ? TextColor.color(0xFFFFFF) : colors.getFirst();
        TextColor to = colors.size() > 1 ? colors.getLast() : from;
        button(FROM, ColorMenu.swatch(bukkit(from), "<white><bold>Dégradé : début", List.of(
                "<gray>Couleur de la première lettre.", "<" + TextStyle.hex(from) + ">■ <white>" + TextStyle.hex(from), "",
                "<yellow>Clic : choisir dans la palette")), c -> pickColor("<dark_aqua><bold>Début du dégradé",
                bukkit(from), false, chosen -> apply(style.withColors(gradient(adventure(chosen), to)))));
        button(TO, ColorMenu.swatch(bukkit(to), "<white><bold>Dégradé : fin", List.of(
                "<gray>Couleur de la dernière lettre.", "<" + TextStyle.hex(to) + ">■ <white>" + TextStyle.hex(to), "",
                "<yellow>Clic : choisir dans la palette")), c -> pickColor("<dark_aqua><bold>Fin du dégradé",
                bukkit(to), false, chosen -> apply(style.withColors(gradient(from, adventure(chosen))))));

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
                Msg.item(bare ? "<green>Actuel" : "<yellow>Clic : retirer la couleur"))),
                bare ? null : c -> applyPlain(style.withColors(List.of())));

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
                    Msg.item("<yellow>Clic : " + (on ? "désactiver" : "activer")))), on), c -> apply(style.with(d, !on)));
        }

        boolean styledAtAll = !style.equals(TextStyle.NONE) || !bare;
        button(RESET, Icons.of(Material.BUCKET, Msg.item("<white><bold>Texte brut"), List.of(
                Msg.item("<gray>Retire couleur et mise en forme."),
                Component.empty(),
                Msg.item("<gray>Aperçu :"),
                preview(TextStyle.NONE, plain, normal),
                Component.empty(),
                Msg.item(styledAtAll ? "<yellow>Clic : tout retirer" : "<green>Actuel"))),
                styledAtAll ? c -> applyPlain(TextStyle.NONE) : null);

        for (int i = 0; i < PRESETS.size() && i < PRESET_SLOTS.length; i++) {
            Preset p = PRESETS.get(i);
            boolean active = p.colors().equals(colors);
            TextStyle next = style.withColors(p.colors());
            ItemStack icon = Icons.of(p.icon(), ItemText.parse(new TextStyle(p.colors(), true, false, false, false)
                    .apply(p.name())), List.of(
                    Msg.item("<gray>Aperçu :"),
                    preview(next, plain, base),
                    Component.empty(),
                    Msg.item(active ? "<green>Dégradé actuel" : "<yellow>Clic : appliquer")));
            button(PRESET_SLOTS[i], Icons.glow(icon, active), active ? null : c -> apply(next));
        }

        List<String> info = new ArrayList<>(List.of(
                "<gray>Le texte ne change pas : seule sa",
                "<gray>mise en forme est réglée ici. Pour",
                "<gray>changer le texte : menu précédent."));
        if (!styled.exact() && !matchesTier) {
            info.addAll(List.of("", "<gold>Ce texte a été mis en forme à la main",
                    "<gold>(balises, codes &, charte de rareté) :",
                    "<gold>le régler ici remplace cette forme."));
        }
        button(INFO, Icons.of(Material.BOOK, "<gold><bold>" + title, info), null);
    }

    /** Le texte avec ce style, tel qu'il s'affichera sur l'item ({@code base} : couleur quand il n'en a pas). */
    private static Component preview(TextStyle style, String plain, TextColor base) {
        return ItemText.parse(style.apply(plain)).colorIfAbsent(base);
    }

    /**
     * Couleur que Minecraft donne à un nom sans couleur : celle de la rareté, un cran plus haut si l'item est
     * enchanté (règle du jeu).
     */
    private static TextColor nameColor(ItemStack item) {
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

    private boolean apply(TextStyle style) {
        boolean ok = subject.apply(style);
        refresh();
        return ok;
    }

    private void applyPlain(TextStyle style) {
        subject.applyPlain(style);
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
