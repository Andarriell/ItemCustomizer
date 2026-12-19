package fr.andariell.itemcustomizer.pack;

import fr.andariell.itemcustomizer.text.TextWidth;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipFramesTest {

    private static final Set<String> TIERS = Set.of("rare");
    private static final List<Integer> MENUS = List.of(100, 170, 240);
    private static final TooltipFrames FRAMES = new TooltipFrames(TIERS, false, List.of(170, 200, 240), MENUS, false, 0);
    private static final TooltipFrames INDENTED = new TooltipFrames(TIERS, false, List.of(170, 200, 240), MENUS, false, 6);
    private static final TooltipFrames CENTERED = new TooltipFrames(TIERS, false, List.of(170, 200, 240), MENUS, true, 0);

    private static final Component HEADER = Component.text("— Objet rare —");

    private static List<Component> lore(String... lines) {
        return Stream.of(lines).<Component>map(Component::text).toList();
    }

    /** Les lignes du palier sont ici la dernière et, avec un en-tête, la première. */
    private static TooltipFrames.Frame frame(TooltipFrames frames, Component name, List<Component> lore) {
        BitSet tier = new BitSet();
        for (int i = 0; i < lore.size(); i++) if (lore.get(i).equals(Component.text("Rare")) || lore.get(i).equals(HEADER)) tier.set(i);
        return frames.frame("rare", name, lore, tier, true);
    }

    /** Place prise par une ligne avec les espaces du pack : U+E000 avance de 1 pixel, U+E001 de 2, U+E002 de 4... */
    private static int shown(Component line) {
        int width = TextWidth.of(line);
        for (Component c : line.children()) width += gap(c);
        return width + gap(line);
    }

    private static int gap(Component c) {
        int width = 0;
        if (c.font() == null || !c.font().asString().equals("itemcustomizer:espaces")) return 0;
        for (char space : ((TextComponent) c).content().toCharArray()) width += 1 << space - '\uE000';
        return width;
    }

    @Test
    void withoutWidthsTheTextIsUntouched() {
        List<Component> lore = lore("Une ligne", "", "Rare");
        TooltipFrames.Frame f = frame(new TooltipFrames(TIERS, false, List.of(), List.of(), false, 0), Component.text("Épée"), lore);
        assertEquals("itemcustomizer:infobulle/rare", f.style().asString());
        assertSame(lore, f.lore());
    }

    @Test
    void tooltipIsExactlyAsWideAsTheDrawing() {
        for (int letters = 1; letters <= 40; letters++) {
            for (List<Component> lore : List.of(lore("a".repeat(letters), "", "✦✦ Rare"), lore("a".repeat(letters)))) {
                TooltipFrames.Frame f = frame(FRAMES, Component.text("Épée"), lore);
                int wanted = 6 * letters <= 170 ? 170 : 6 * letters <= 200 ? 200 : 240;
                assertEquals("itemcustomizer:infobulle/rare_" + wanted, f.style().asString());
                assertEquals(wanted, f.lore().stream().mapToInt(TooltipFramesTest::shown).max().orElseThrow());
            }
        }
    }

    /** Le dessin des deux seulement si le pack l'a ; jamais un nom que le pack n'a pas (le jeu montrerait un damier). */
    @Test
    void drawingOfATierWithAnExtra() {
        Set<String> tiers = Set.of("rare", "maudit");
        TooltipFrames plain = new TooltipFrames(tiers, false, List.of(), List.of(), false, 0);
        TooltipFrames both = new TooltipFrames(tiers, true, List.of(170), List.of(), false, 0);
        assertEquals("rare", plain.art("rare", "maudit"));
        assertEquals("rare/maudit", both.art("rare", "maudit"));
        for (TooltipFrames f : List.of(plain, both)) {
            assertEquals("rare", f.art("rare", null));
            assertEquals("maudit", f.art("maudit", null), "ajout seul");
            assertEquals("rare", f.art("rare", "unique"));
            assertEquals("maudit", f.art("divin", "maudit"));
            assertNull(f.art("divin", "unique"));
            assertNull(f.art(null, null));
            assertNull(f.art("../rare", "MAUDIT !"), "un item de joueur peut contenir n'importe quoi");
        }
        assertEquals("itemcustomizer:infobulle/rare/maudit_170",
                both.frame("rare/maudit", Component.text("Épée"), lore("x"), new BitSet(), true).style().asString());
    }

    @Test
    void longNameCountsAndTooLongKeepsTheLargest() {
        assertEquals("itemcustomizer:infobulle/rare_200",
                frame(FRAMES, Component.text("a".repeat(33)), lore("Rare")).style().asString());
        List<Component> lore = lore("a".repeat(60));
        TooltipFrames.Frame f = frame(FRAMES, null, lore);
        assertEquals("itemcustomizer:infobulle/rare_240", f.style().asString());
        assertSame(lore, f.lore(), "rien à élargir");
    }

    @Test
    void blankLineIsPreferred() {
        List<Component> out = frame(FRAMES, null, lore("Symbole inconnu ☃", "", "Rare")).lore();
        assertEquals(170, shown(out.get(1)));
        assertEquals(Component.text("Symbole inconnu ☃"), out.getFirst());
        assertEquals(Component.text("Rare"), out.getLast());
        assertEquals(List.of(), frame(FRAMES, null, List.of()).lore(), "sans description, pas de ligne en plus");
    }

    @Test
    void wideningCanBeUndone() {
        List<Component> lore = new ArrayList<>(lore("Une ligne", "", "Rare"));
        lore.add(Component.text("").append(Component.text("deux")).append(Component.text("morceaux")));
        for (List<Component> before : List.of(lore, lore("Rare"), lore(""))) {
            List<Component> wide = frame(FRAMES, null, before).lore();
            assertTrue(wide.stream().anyMatch(l -> shown(l) == 170));
            assertEquals(before, TooltipFrames.originalLore(wide));
        }
    }

    @Test
    void everyLineLeavesTheCorners() {
        for (int letters = 1; letters <= 45; letters++) {
            Component name = Component.text("a".repeat(letters)).color(NamedTextColor.GOLD);
            for (List<Component> before : List.of(lore("Une ligne", "", "Rare"), lore("Une ligne", "Rare"), lore("a".repeat(letters)))) {
                TooltipFrames.Frame f = frame(INDENTED, name, before);
                int text = 6 * letters + 12, wanted = text <= 170 ? 170 : text <= 200 ? 200 : Math.max(240, text);
                assertEquals("itemcustomizer:infobulle/rare_" + Math.min(wanted, 240), f.style().asString());
                assertEquals(name, f.name().children().get(1));
                assertEquals(6, gap(f.name().children().getFirst()));
                assertEquals(6, gap(f.name().children().getLast()));
                assertEquals(before.size(), f.lore().size(), "aucune ligne en plus");
                assertEquals(wanted, f.lore().stream().mapToInt(TooltipFramesTest::shown).max().orElseThrow(), "même vide à droite");
                for (int i = 0; i < before.size(); i++) {
                    if (TextWidth.of(before.get(i)) > 0) assertEquals(6, gap(f.lore().get(i).children().getFirst()));
                }
                assertEquals(before, TooltipFrames.originalLore(f.lore()));
                assertEquals(name, TooltipFrames.originalName(f.name()));
                assertFalse(TooltipFrames.isBorrowed(f.name()));
            }
        }
        Component name = Component.text("Épée");
        assertSame(name, INDENTED.frame("rare", name, lore("Rare"), new BitSet(), false).name(), "devant une enclume");
        assertEquals(6, gap(INDENTED.button(name, lore("Une ligne")).name().children().getFirst()), "les boutons aussi");
        List<Component> lore = lore("Rare");
        assertSame(lore, frame(new TooltipFrames(TIERS, false, List.of(), List.of(), false, 6), name, lore).lore(), "sans largeurs, pas de police d'espaces");
        assertEquals(frame(CENTERED, name, lore).lore(), frame(new TooltipFrames(TIERS, false, List.of(170, 200, 240), MENUS, true, 6), name, lore).lore(),
                "centré : sans effet");
    }

    @Test
    void nameAndTierAreInTheMiddle() {
        for (int letters = 1; letters <= 45; letters++) {
            Component name = Component.text("a".repeat(letters)).color(NamedTextColor.GOLD);
            TooltipFrames.Frame f = frame(CENTERED, name, List.of(HEADER, Component.text("Une ligne"), Component.empty(), Component.text("Rare")));
            int wanted = 6 * letters + 20 <= 170 ? 170 : 6 * letters + 20 <= 200 ? 200 : Math.max(240, 6 * letters + 20);
            assertEquals("itemcustomizer:nom", f.name().font().asString());
            List<Component> parts = f.name().children();
            assertEquals(name, parts.get(1));
            assertTrue(gap(parts.get(0)) >= 10, "loin des coins");
            assertEquals(gap(parts.get(0)), gap(parts.get(2)), 1, "au milieu");
            assertEquals(wanted, gap(parts.get(0)) + TextWidth.of(name) + gap(parts.get(2)));

            assertEquals(5, f.lore().size(), "une ligne vide de plus");
            assertEquals(wanted, shown(f.lore().get(0)));
            for (int tierLine : new int[]{1, 4}) {
                Component line = f.lore().get(tierLine);
                assertEquals((wanted - TextWidth.of(line)) / 2, gap(line.children().getFirst()));
            }
            assertEquals(Component.text("Une ligne"), f.lore().get(2), "la description reste à gauche");
        }
    }

    @Test
    void nameThatCannotBeMovedStays() {
        for (Component name : List.of(Component.translatable("item.minecraft.diamond_sword"), Component.text("Меч"),
                Component.text("a").append(Component.text("b").font(Key.key("monpack:police"))))) {
            assertSame(name, frame(CENTERED, name, lore("Rare")).name());
        }
        Component name = Component.text("Épée ⚔ ✦");
        assertNotSame(name, frame(CENTERED, name, lore("Rare")).name());
        assertSame(name, CENTERED.frame("rare", name, lore("Rare"), new BitSet(), false).name(), "devant une enclume");
        assertNull(frame(CENTERED, null, lore("Rare")).name());
    }

    @Test
    void centeringCanBeUndone() {
        Component name = Component.text("").append(Component.text("Cou").color(NamedTextColor.GOLD)).append(Component.text("ronne"));
        for (List<Component> before : List.of(List.<Component>of(), lore("Rare"), lore(""), lore("", "Rare"), lore("Une ligne", "", "Rare"),
                List.<Component>of(HEADER, Component.text("a"), Component.empty(), Component.text("Rare")))) {
            TooltipFrames.Frame f = frame(CENTERED, name, before);
            assertEquals(170, f.lore().stream().mapToInt(TooltipFramesTest::shown).max().orElseThrow(), before.toString());
            assertEquals(before, TooltipFrames.originalLore(f.lore()));
            assertEquals(name, TooltipFrames.originalName(f.name()));
        }
        assertEquals(name, TooltipFrames.originalName(name), "un nom jamais déplacé ne change pas");
    }

    @Test
    void anvilTextLosesOnlyOurSpaces() {
        assertEquals("Épée du roi", TooltipFrames.typed("\uE001\uE005Épée du roi\uE003"));
        assertEquals("Épée \uE001 du roi", TooltipFrames.typed("Épée \uE001 du roi"), "un symbole au milieu vient du joueur");
        assertEquals("", TooltipFrames.typed("\uE000\uE001"));
        assertEquals("", TooltipFrames.typed(""));
    }

    @Test
    void buttonsHaveTheirOwnFrameAndWidths() {
        TooltipFrames.Frame close = CENTERED.button(Component.text("Fermer"), List.of());
        assertEquals("itemcustomizer:infobulle-menu_100", close.style().asString());
        assertEquals(1, close.lore().size(), "la ligne qui donne sa largeur à l'infobulle");
        assertEquals(100, shown(close.lore().getFirst()));
        assertEquals(gap(close.name().children().get(0)), gap(close.name().children().get(2)), 1, "au milieu");

        List<Component> lore = lore("Une ligne", "", "Clic : ouvrir");
        TooltipFrames.Frame open = CENTERED.button(Component.text("a".repeat(20)), lore);
        assertEquals("itemcustomizer:infobulle-menu_170", open.style().asString());
        assertEquals(lore, open.lore().subList(1, 4), "le texte reste à gauche");

        assertEquals("itemcustomizer:infobulle-menu_170", CENTERED.button(null, lore).style().asString(), "nom d'origine : place supposée");
        assertEquals("itemcustomizer:infobulle-menu_100", FRAMES.button(Component.text("Fermer"), lore("Une ligne")).style().asString());
    }

    @Test
    void noneMeansNothingToSend() {
        assertTrue(TooltipFrames.NONE.none());
        assertFalse(new TooltipFrames(Set.of(), false, List.of(), MENUS, true, 0).none());
        assertFalse(new TooltipFrames(TIERS, false, List.of(), List.of(), false, 0).none());
        assertTrue(INDENTED.movesNames() && CENTERED.movesNames());
        assertFalse(FRAMES.movesNames() || new TooltipFrames(TIERS, false, List.of(), List.of(), false, 6).movesNames());
    }
}
