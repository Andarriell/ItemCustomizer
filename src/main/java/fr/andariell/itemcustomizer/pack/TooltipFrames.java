package fr.andariell.itemcustomizer.pack;

import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.TextWidth;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

/**
 * Cadre d'infobulle de chaque palier de rareté, et celui des boutons de menu ({@link MenuButton}). Il n'est jamais écrit dans
 * l'item du serveur : il est ajouté à la copie envoyée à un joueur qui a chargé le pack ({@link PacketItems}). Sans le pack, le jeu
 * dessinerait un damier violet à la place de l'infobulle ; ainsi, qui ne l'a pas garde l'infobulle ordinaire, et les items existants
 * ont leur cadre sans être refaits.
 * <p>
 * Un item qui a un palier et un ajout montre le dessin des deux, « PALIER/AJOUT », s'il est dans le pack ({@code combined}) ; sinon
 * celui du palier.
 * <p>
 * Convenu avec le pack (voir README) : le style « itemcustomizer:infobulle/PALIER », ou « .../PALIER_LARGEUR » si config.yml donne
 * des largeurs ; pour les boutons, toujours « itemcustomizer:infobulle-menu_LARGEUR ». Avec une largeur, l'infobulle est élargie
 * exactement à celle du dessin, pour qu'un ornement placé au milieu du cadre y reste sans être déformé. C'est fait avec la police
 * « itemcustomizer:espaces » : U+E000 avance de 1 pixel, U+E001 de 2, U+E002 de 4, et ainsi de suite jusqu'à U+E009 (512).
 * <p>
 * Avec {@code centered}, le nom et les lignes du palier sont mis au milieu et une ligne vide suit le nom. Le nom est écrit avec la
 * police « itemcustomizer:nom », la même que celle du jeu, 3 pixels plus bas : il laisse la place à l'ornement du haut.
 * <p>
 * Sans {@code centered}, tout reste à gauche : {@code indent} pixels devant chaque ligne l'écartent des coins du cadre. Les lignes
 * que le jeu ajoute lui-même (enchantements, attributs...) n'existent que chez le client : elles gardent leur place.
 *
 * @param tiers    paliers et ajouts dont le pack contient le cadre
 * @param combined il contient aussi celui de chaque palier avec chaque ajout de cette liste
 * @param widths   largeurs de texte dessinées, de la plus petite à la plus grande ; vide : un seul cadre par palier
 * @param menus    largeurs dessinées pour les boutons de menu ; vide : leur infobulle reste ordinaire
 * @param centered nom et palier au milieu (demande des largeurs)
 * @param indent   sans {@code centered}, pixels devant chaque ligne (demande des largeurs, donc la police des espaces)
 */
record TooltipFrames(Set<String> tiers, boolean combined, List<Integer> widths, List<Integer> menus, boolean centered, int indent) {

    static final TooltipFrames NONE = new TooltipFrames(Set.of(), false, List.of(), List.of(), false, 0);
    private static final String NAMESPACE = "itemcustomizer", FOLDER = "infobulle/", MENU = "infobulle-menu";
    private static final Key SPACES = Key.key(NAMESPACE, "espaces"), NAMES = Key.key(NAMESPACE, "nom");
    private static final char FIRST_SPACE = '\uE000';
    private static final int SPACE_BITS = 10;
    /** Place gardée de chaque côté d'un nom centré : les coins du cadre. */
    private static final int CORNER = 10;
    /** Place supposée d'un nom que seul le client connaît (nom d'origine de l'item) : la plupart tiennent dedans. */
    private static final int UNKNOWN_NAME = 150;

    /** Style à envoyer, avec le nom et la description mis en place. */
    record Frame(Key style, Component name, List<Component> lore) {
    }

    /** Aucun cadre : rien à changer dans les paquets. */
    boolean none() {
        return tiers.isEmpty() && menus.isEmpty();
    }

    /** Les noms envoyés portent-ils des espaces ? Une enclume les recopierait dans sa zone de texte. */
    boolean movesNames() {
        return centered || indent > 0 && !(widths.isEmpty() && menus.isEmpty());
    }

    /**
     * L'item avec son cadre, dans une copie ; null : rien à changer (ni palier ni bouton, pas de cadre, ou style déjà choisi). Un
     * bouton qui porte un palier le montre : c'est un aperçu.
     *
     * @param moveName faux : garder le nom tel quel
     */
    ItemStack dress(ItemStack item, boolean moveName) {
        if (none() || item.isEmpty() || item.hasData(DataComponentTypes.TOOLTIP_STYLE)) return null;
        String art = art(TextEditor.rarity(item), TextEditor.rarityExtra(item));
        boolean tiered = art != null;
        if (!tiered && (menus.isEmpty() || !MenuButton.marked(item))) return null;
        ItemLore lore = item.getData(DataComponentTypes.LORE);
        Component name = item.getData(DataComponentTypes.CUSTOM_NAME);
        List<Component> lines = lore == null ? List.of() : lore.lines();
        Frame frame = tiered
                ? frame(art, name, lines, centered ? TextEditor.rarityLines(item.getItemMeta()) : new BitSet(), moveName)
                : button(name, lines);
        ItemStack out = item.clone();
        out.setData(DataComponentTypes.TOOLTIP_STYLE, frame.style());
        if (frame.name() != name) out.setData(DataComponentTypes.CUSTOM_NAME, frame.name());
        else if (name == null && moveName && !centered && indent > 0 && !(tiered ? widths : menus).isEmpty()) {
            out.setData(DataComponentTypes.CUSTOM_NAME, borrowedName(item.effectiveName()));
        }
        if (!frame.lore().isEmpty()) out.setData(DataComponentTypes.LORE, ItemLore.lore(frame.lore()));
        return out;
    }

    /**
     * L'item tel qu'il était avant {@link #dress} ; null : il n'en vient pas. En créatif, c'est le client qui renvoie l'item au
     * serveur : sans cela, le cadre finirait écrit dedans.
     */
    static ItemStack undress(ItemStack item) {
        if (item.isEmpty()) return null;
        Key style = item.getData(DataComponentTypes.TOOLTIP_STYLE);
        if (style == null || !style.namespace().equals(NAMESPACE) || !style.value().startsWith(FOLDER)) return null;
        ItemStack out = item.clone();
        out.resetData(DataComponentTypes.TOOLTIP_STYLE);
        Component name = item.getData(DataComponentTypes.CUSTOM_NAME);
        if (name != null && isBorrowed(name)) out.resetData(DataComponentTypes.CUSTOM_NAME);
        else if (name != null) out.setData(DataComponentTypes.CUSTOM_NAME, originalName(name));
        ItemLore lore = item.getData(DataComponentTypes.LORE);
        if (lore != null && !lore.lines().isEmpty()) {
            List<Component> lines = originalLore(lore.lines());
            if (lines.isEmpty()) out.resetData(DataComponentTypes.LORE);
            else out.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        }
        return out;
    }

    /** Dessin de cette rareté (identifiants notés dans l'item, ou null) ; null : le pack n'en a pas. */
    String art(String tier, String extra) {
        boolean first = tier != null && tiers.contains(tier), second = extra != null && tiers.contains(extra);
        if (first && second && combined) return tier + "/" + extra;
        return first ? tier : second ? extra : null;
    }

    /**
     * @param art       voir {@link #art}
     * @param tierLines numéros des lignes écrites par le palier, à centrer avec le nom
     */
    Frame frame(String art, Component name, List<Component> lore, BitSet tierLines, boolean moveName) {
        if (widths.isEmpty()) return new Frame(Key.key(NAMESPACE, FOLDER + art), name, lore);
        return frame(FOLDER + art, widths, name, lore, tierLines, moveName);
    }

    /** Cadre d'un bouton de menu. */
    Frame button(Component name, List<Component> lore) {
        return frame(MENU, menus, name, lore, new BitSet(), true);
    }

    private Frame frame(String path, List<Integer> widths, Component name, List<Component> lore, BitSet tierLines, boolean moveName) {
        // Un nom que le pack ne saurait pas écrire plus bas (traduit par le jeu, autre alphabet) reste à sa place.
        boolean move = centered && moveName && name != null && TextWidth.known(name);
        int text = name == null ? UNKNOWN_NAME : TextWidth.of(name) + (move ? 2 * CORNER : 0);
        for (Component line : lore) text = Math.max(text, TextWidth.of(line));
        int side = centered ? 0 : indent;
        text += 2 * side; // autant à droite : une ligne qui remplit l'infobulle ne touche pas l'autre bord
        int width = widths.getLast();
        for (int w : widths) {
            if (w >= text) {
                width = w;
                break;
            }
        }
        Key style = Key.key(NAMESPACE, path + "_" + width);
        if (!centered) {
            return new Frame(style, side > 0 && moveName && name != null ? indentedName(name) : name,
                    side > 0 || text < width ? widen(lore, Math.max(width, text), side) : lore);
        }
        int shown = Math.max(width, text); // un texte plus large que tous les dessins étire le dernier
        return new Frame(style, move ? centeredName(name, shown) : name, airy(lore, tierLines, shown));
    }

    // ------------------------------------------------------------------ nom et palier au milieu

    /** Espaces des deux côtés : le même nom est aussi écrit au milieu de l'écran quand l'item est pris en main. */
    private static Component centeredName(Component name, int width) {
        int free = width - TextWidth.of(name), left = free / 2;
        return Component.text("").font(NAMES).append(spaces(left)).append(name).append(spaces(free - left));
    }

    /** Une ligne vide sous le nom, qui donne aussi sa largeur à l'infobulle, et les lignes du palier au milieu. */
    private static List<Component> airy(List<Component> lore, BitSet tierLines, int width) {
        List<Component> out = new ArrayList<>(lore.size() + 1);
        boolean blank = !lore.isEmpty() && ItemText.isBlank(lore.getFirst());
        if (!blank) out.add(spaces(width));
        for (int i = 0; i < lore.size(); i++) {
            Component line = lore.get(i);
            int free = width - TextWidth.of(line);
            if (i == 0 && blank) out.add(Component.textOfChildren(line, spaces(free)));
            else if (tierLines.get(i) && free >= 2 && TextWidth.known(line) && !ItemText.isBlank(line)) {
                out.add(Component.textOfChildren(spaces(free / 2), line));
            } else out.add(line);
        }
        return out;
    }

    /** Le nom d'avant {@link #centeredName} ou {@link #indentedName}. */
    static Component originalName(Component name) {
        if (!startsWithSpaces(name)) return name;
        return name.children().stream().filter(c -> !isSpaces(c)).findFirst().orElse(name);
    }

    // ------------------------------------------------------------------ texte écarté du bord

    /** Espaces des deux côtés, comme {@link #centeredName} et pour la même raison. */
    private Component indentedName(Component name) {
        return Component.textOfChildren(spaces(indent), name, spaces(indent));
    }

    /**
     * Un item sans nom à lui : celui que le jeu lui donne, écarté du bord. Sans espaces à la fin, pour savoir au retour qu'il
     * n'avait pas de nom. Le jeu met en italique tout nom ajouté : pas celui-ci.
     */
    private Component borrowedName(Component name) {
        return Component.textOfChildren(spaces(indent), name.decoration(TextDecoration.ITALIC, false));
    }

    static boolean isBorrowed(Component name) {
        return startsWithSpaces(name) && name.children().size() == 2;
    }

    private static boolean startsWithSpaces(Component c) {
        return c instanceof TextComponent t && t.content().isEmpty() && !c.children().isEmpty() && isSpaces(c.children().getFirst());
    }

    // ------------------------------------------------------------------ largeur

    /**
     * Élargit une ligne vide s'il y en a une (le résultat est alors exact), sinon la dernière.
     *
     * @param side espace laissé devant chaque ligne
     */
    private static List<Component> widen(List<Component> lore, int width, int side) {
        if (lore.isEmpty()) return lore;
        int at = lore.size() - 1;
        for (int i = 0; i < lore.size(); i++) {
            if (TextWidth.of(lore.get(i)) == 0) {
                at = i;
                break;
            }
        }
        List<Component> out = new ArrayList<>(lore.size());
        for (int i = 0; i < lore.size(); i++) {
            Component line = lore.get(i);
            int before = ItemText.isBlank(line) ? 0 : side;
            List<Component> parts = new ArrayList<>(3);
            if (before > 0) parts.add(spaces(before));
            parts.add(line);
            if (i == at) parts.add(spaces(width - before - TextWidth.of(line)));
            out.add(parts.size() == 1 ? line : Component.textOfChildren(parts.toArray(ComponentLike[]::new)));
        }
        return out;
    }

    /** La description d'avant {@link #widen} ou {@link #airy} : sans la ligne ajoutée ni les espaces. */
    static List<Component> originalLore(List<Component> lore) {
        return lore.stream().filter(line -> !isSpaces(line)).map(TooltipFrames::narrow).toList();
    }

    /** Une ligne sans ses espaces. Vide, elle n'a gardé qu'eux : Adventure retire les textes vides. */
    private static Component narrow(Component line) {
        List<Component> parts = line.children();
        if (!(line instanceof TextComponent t) || !t.content().isEmpty() || parts.isEmpty()) return line;
        int from = isSpaces(parts.getFirst()) ? 1 : 0, to = parts.size();
        if (to > from && isSpaces(parts.getLast())) to--;
        if (to - from == parts.size() || to - from > 1) return line; // pas une ligne que nous avons écartée ou élargie
        return to == from ? Component.empty() : parts.get(from);
    }

    private static boolean isSpaces(Component c) {
        return SPACES.equals(c.font()) && c.children().isEmpty();
    }

    private static Component spaces(int pixels) {
        int width = Math.clamp(pixels, 0, (1 << SPACE_BITS) - 1);
        StringBuilder out = new StringBuilder();
        for (int bit = 0; bit < SPACE_BITS; bit++) if ((width >> bit & 1) != 0) out.append((char) (FIRST_SPACE + bit));
        return Component.text(out.toString()).font(SPACES);
    }

    /** Un nom renvoyé par le client (enclume), sans les espaces qui l'entouraient. */
    static String typed(String name) {
        int from = 0, to = name.length();
        while (from < to && isSpace(name.charAt(from))) from++;
        while (to > from && isSpace(name.charAt(to - 1))) to--;
        return name.substring(from, to);
    }

    private static boolean isSpace(char c) {
        return c >= FIRST_SPACE && c < FIRST_SPACE + SPACE_BITS;
    }
}
