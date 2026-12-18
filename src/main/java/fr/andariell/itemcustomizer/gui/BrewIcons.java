package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.Amount;
import fr.andariell.itemcustomizer.brewing.BrewColor;
import fr.andariell.itemcustomizer.brewing.BrewEffect;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.BrewStep;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Brewery;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.Graded;
import fr.andariell.itemcustomizer.brewing.Quality;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.pack.MenuButton;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.PotionContents;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Icônes et noms français des menus de recettes (boissons, étapes, ingrédients). */
final class BrewIcons {

    /** Nom et icône d'une valeur du fichier ; une valeur inconnue (ajoutée par une autre version) s'affiche telle quelle. */
    record Label(String name, Material icon) {
    }

    private static final Map<String, Label> BARRELS = Map.ofEntries(
            Map.entry("any", new Label("N'importe quel bois", Material.BARREL)),
            Map.entry("oak", new Label("Chêne", Material.OAK_PLANKS)),
            Map.entry("birch", new Label("Bouleau", Material.BIRCH_PLANKS)),
            Map.entry("spruce", new Label("Sapin", Material.SPRUCE_PLANKS)),
            Map.entry("jungle", new Label("Acajou", Material.JUNGLE_PLANKS)),
            Map.entry("acacia", new Label("Acacia", Material.ACACIA_PLANKS)),
            Map.entry("dark_oak", new Label("Chêne noir", Material.DARK_OAK_PLANKS)),
            Map.entry("crimson", new Label("Carmin", Material.CRIMSON_PLANKS)),
            Map.entry("warped", new Label("Biscornu", Material.WARPED_PLANKS)),
            Map.entry("cherry", new Label("Cerisier", Material.CHERRY_PLANKS)),
            Map.entry("bamboo", new Label("Bambou", Material.BAMBOO_PLANKS)),
            Map.entry("mangrove", new Label("Palétuvier", Material.MANGROVE_PLANKS)),
            Map.entry("pale_oak", new Label("Chêne pâle", Material.PALE_OAK_PLANKS)),
            Map.entry("copper", new Label("Cuivre", Material.CUT_COPPER)));

    private static final Map<String, Label> CAULDRONS = Map.of(
            "water", new Label("Eau", Material.WATER_BUCKET),
            "lava", new Label("Lave", Material.LAVA_BUCKET),
            "snow", new Label("Neige poudreuse", Material.POWDER_SNOW_BUCKET),
            "brew", new Label("Une boisson versée dedans", Material.POTION));

    private static final Map<String, Label> MODIFIERS = Map.of(
            "alcohol", new Label("Alcool", Material.HONEY_BOTTLE),
            "alcohol_addiction", new Label("Accoutumance à l'alcool", Material.SOUL_LANTERN),
            "toxins", new Label("Toxines", Material.SPIDER_EYE),
            "hangover", new Label("Gueule de bois", Material.ANVIL));

    private BrewIcons() {
    }

    static Label barrel(String type) {
        return type == null ? new Label("à choisir", Material.BARREL) : BARRELS.getOrDefault(type, new Label(type, Material.BARREL));
    }

    static Label cauldron(String type) {
        return type == null ? new Label("N'importe lequel", Material.CAULDRON)
                : CAULDRONS.getOrDefault(type, new Label(type, Material.CAULDRON));
    }

    static Label modifier(String name) {
        return MODIFIERS.getOrDefault(name, new Label(name, Material.POTION));
    }

    static Material kind(BrewStep.Kind kind) {
        return switch (kind) {
            case null -> Material.BARRIER;
            case COOK -> Material.CAMPFIRE;
            case MIX -> Material.CAULDRON;
            case DISTILL -> Material.BREWING_STAND;
            case AGE -> Material.BARREL;
        };
    }

    /** Couleur de la boisson pour cette qualité ; orange si elle manque ou ne se lit pas. */
    static Color color(BrewRecipe r, Grade g) {
        Quality<String> q = r.text(BrewRecipe.COLOR);
        Integer rgb = q == null ? null : BrewColor.read(q.get(g));
        return Color.fromRGB(rgb == null ? 0xFFA500 : rgb);
    }

    /** Nom de la boisson pour cette qualité, en couleur. */
    static Component name(BrewRecipe r, Grade g) {
        Quality<String> q = r.text(BrewRecipe.NAME);
        return q == null || q.get(g).isBlank() ? Msg.item("<dark_gray>(sans nom)") : ItemText.parse(q.get(g));
    }

    /** Bouteille de la couleur de la boisson, avec ces lignes sous son nom. */
    static ItemStack drink(BrewRecipe r, Grade g, List<Component> lore) {
        ItemStack it = Icons.of(Material.POTION, name(r, g), lore);
        it.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().customColor(color(r, g)).build());
        // Sans « Aucun effet », que Minecraft ajoute sous une potion vide.
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        return Icons.glow(it, r.flags(BrewRecipe.GLINT, false).get(g));
    }

    /** La boisson telle qu'elle sera servie : sa description, puis ses effets (que le jeu cache sur une boisson). */
    static ItemStack preview(BrewRecipe r, Grade g) {
        List<Component> lore = new ArrayList<>();
        for (Graded line : r.lines(BrewRecipe.LORE)) {
            if (line.grade() == null || line.grade() == g) lore.add(ItemText.parse(line.text()));
        }
        lore.add(Component.empty());
        lore.add(Msg.item("<dark_gray>Aperçu : qualité " + Grade.show(g)));
        for (Graded line : r.lines(BrewRecipe.EFFECTS)) {
            if (line.grade() != null && line.grade() != g) continue;
            lore.add(Msg.item("<dark_gray>Effet : ").append(effect(line.text())));
        }
        return drink(r, g, lore);
    }

    /** « Vitesse II, 30 s » ; le texte brut s'il est illisible. */
    static Component effect(String raw) {
        if (BrewEffect.reversed(raw) != null) {
            return Msg.item("<red><raw> (à l'envers : ouvre-le et valide pour corriger)", Msg.ph("raw", raw));
        }
        BrewEffect e = BrewEffect.read(raw);
        PotionEffectType type = e == null ? null : effectType(e.type());
        if (type == null) return Msg.item("<red><raw> (illisible)", Msg.ph("raw", raw));
        String level = range(e.minAmplifier() + 1, e.maxAmplifier() + 1);
        String time = e.maxSeconds() == 0 ? "" : ", " + (e.minSeconds() == e.maxSeconds() ? Values.time(e.minSeconds())
                : Values.time(e.minSeconds()) + " à " + Values.time(e.maxSeconds()));
        return Component.empty().append(Pickers.effectName(type)).append(Msg.item("<gray> niveau " + level + time))
                .decoration(TextDecoration.ITALIC, false);
    }

    /** L'icône d'un effet d'une recette, avec ces lignes sous son nom ; une fiole s'il est illisible. */
    static ItemStack effectIcon(Player viewer, String raw, List<Component> lore) {
        BrewEffect e = BrewEffect.read(raw);
        PotionEffectType type = e == null ? null : effectType(e.type());
        return type == null ? Icons.of(Material.POTION, effect(raw), lore) : Icons.effect(viewer, type, effect(raw), lore);
    }

    @SuppressWarnings("deprecation") // la même recherche que TheBrewingProject (accepte aussi les anciens noms)
    static PotionEffectType effectType(String name) {
        return PotionEffectType.getByName(name);
    }

    private static String range(int min, int max) {
        return min == max ? String.valueOf(min) : min + " à " + max;
    }

    /** « Cuire 8 min (eau) », ou ce qui manque. */
    static String summary(BrewStep s, BrewTime.Units units) {
        BrewStep.Kind kind = s.kind();
        if (kind == null) return "<red>étape illisible";
        Double time = s.time(units);
        return "<white>" + kind.label + " <gray>" + switch (kind) {
            case COOK, MIX -> (time == null ? "<red>durée ?" : Values.number(round(time)) + " min")
                    + (s.cauldron() == null ? "" : " — " + Msg.escape(cauldron(s.cauldron()).name().toLowerCase(Locale.ROOT)));
            case DISTILL -> s.runs() == 0 ? "<red>passages ?" : s.runs() + " fois";
            case AGE -> (time == null ? "<red>durée ?" : Values.number(round(time)) + (time < 2 ? " an" : " ans")) + " — "
                    + Msg.escape(barrel(s.barrel()).name().toLowerCase(Locale.ROOT));
        };
    }

    static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** Une ligne par étape, suivie de ses ingrédients. */
    static List<Component> steps(ItemCustomizerPlugin plugin, BrewRecipe r, BrewTime.Units units) {
        List<Component> out = new ArrayList<>();
        int n = 1;
        for (BrewStep s : r.steps()) {
            out.add(Msg.item("<dark_gray>" + n++ + ". " + summary(s, units)));
            List<Amount> in = s.kind() != null && s.kind().cauldron() ? s.ingredients() : List.of();
            for (int i = 0; i < in.size(); i += 3) {
                List<Component> row = new ArrayList<>();
                for (Amount a : in.subList(i, Math.min(in.size(), i + 3))) {
                    row.add(Component.text(a.amount() + " ").append(ingredientName(plugin, a.key())));
                }
                out.add(Msg.item("<dark_gray>    <list>", Msg.ph("list", Component.join(JoinConfiguration.commas(true), row))));
            }
        }
        return out;
    }

    /** Item de Minecraft de cet ingrédient, ou null s'il vient d'ailleurs. */
    private static Material vanilla(String key) {
        String id = Amount.id(key);
        if (id.indexOf(':') >= 0 || id.startsWith("#")) return null;
        Material m = Material.matchMaterial(id);
        return m == null || !m.isItem() || m.isAir() ? null : m;
    }

    /** Nom d'un ingrédient : celui du jeu (traduit par le client), de l'item de la bibliothèque, ou son identifiant. */
    static Component ingredientName(ItemCustomizerPlugin plugin, String key) {
        Material m = vanilla(key);
        if (m != null) return Component.translatable(m);
        String id = Amount.id(key);
        if (id.startsWith("itemcustomizer:")) {
            Component name = plugin.integrations().ingredients().displayName(id.substring("itemcustomizer:".length()));
            if (name != null) return name;
        }
        return Component.text(id.startsWith("brewery:") ? id.substring("brewery:".length())
                : id.startsWith("#brewery:") ? "groupe " + id.substring("#brewery:".length()) : id);
    }

    /** L'ingrédient, avec ces lignes à la place de sa description ; une barrière s'il est introuvable. */
    static ItemStack ingredient(ItemCustomizerPlugin plugin, String key, List<Component> lore) {
        Material m = vanilla(key);
        String id = Amount.id(key);
        Component name = ingredientName(plugin, key).colorIfAbsent(NamedTextColor.WHITE);
        if (m != null) return Icons.of(m, name, lore);
        if (id.startsWith("#")) return Icons.of(Material.BUNDLE, name, lore);
        Brewery b = plugin.recipes().brewery();
        ItemStack it = b == null ? null : b.icon(key);
        if (it == null || it.isEmpty()) {
            return Icons.of(id.startsWith("brewery:") ? Material.POTION : Material.BARRIER, name, lore);
        }
        it = MenuButton.mark(it.asOne());
        it.resetData(DataComponentTypes.TOOLTIP_DISPLAY); // une infobulle masquée cacherait les instructions
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore.stream().map(l -> l.decoration(TextDecoration.ITALIC, false)).toList());
        });
        return it;
    }
}
