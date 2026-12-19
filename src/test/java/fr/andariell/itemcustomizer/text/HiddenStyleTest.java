package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HiddenStyleTest {

    private static String shown(String source) {
        return HiddenStyle.shown(source, ItemText.parse(source));
    }

    private static String typed(String source, String typed) {
        return HiddenStyle.typed(source, ItemText.parse(source), typed);
    }

    /** Effets réglés dans le menu ou écrits à la main : seuls les mots se voient, et les effets restent. */
    @Test
    void effectsOfTheWholeTextAreHiddenAndKept() {
        for (String tags : new String[]{"<italic><color:#aaaaaa>", "<bold><gradient:#ff8800:#ffdd55>", "<red>", "<bold><gold>",
                "<gold><bold>", "&c&l", "<gradient:red:gold>", "<gradient:#ff4500:#ffd700:#00ff00>", ""}) {
            assertEquals("Lame du Solstice", shown(tags + "Lame du Solstice"), tags);
            assertEquals(letters(ItemText.parse(tags + "Lame de givre")),
                    letters(ItemText.parse(typed(tags + "Lame du Solstice", "Lame de givre"))), tags);
        }
    }

    private static String letters(Component c) {
        TextStyle s = TextStyle.guess(c);
        return ItemText.plain(c) + s.prefix();
    }

    /** Un texte dont les effets changent en route ne peut pas être montré sans ses balises. */
    @Test
    void mixedEffectsStayVisible() {
        for (String source : new String[]{"<red>Danger <gold>et or", "<bold>Gras</bold> puis non", "<rainbow>Arc-en-ciel",
                "<obfuscated>secret", "Vie : &c♥♥"}) {
            assertEquals(source, shown(source));
            assertEquals("Autre", typed(source, "Autre"), "rien à garder");
        }
    }

    @Test
    void aTagTypedByHandReplacesTheEffects() {
        assertEquals("<red>Danger", typed("<bold><color:#aaaaaa>Calme", "<red>Danger"));
        assertEquals("&6Or", typed("<bold>Calme", "&6Or"));
        assertEquals("<bold>Pain & beurre", typed("<bold>Calme", "Pain & beurre"));
    }

    /** Des mots qui ressemblent à une balise : on montre la source, sinon ils seraient relus comme une balise. */
    @Test
    void wordsThatLookLikeTags() {
        String source = "<bold>" + Msg.escape("écrire <red> ici");
        assertEquals(source, shown(source));
    }

    /** Item venu d'un autre plugin, sans texte source : mêmes effets, mêmes règles. */
    @Test
    void textFromElsewhere() {
        Component c = Component.text("Épée", net.kyori.adventure.text.format.NamedTextColor.RED, TextDecoration.BOLD);
        assertEquals("Épée", HiddenStyle.shown("", c));
        assertEquals("<bold><color:#ff5555>Hache", HiddenStyle.typed("", c, "Hache"));
        Component other = Component.text("glyphe").font(net.kyori.adventure.key.Key.key("pack:icones"));
        assertEquals(TextSource.editable("", other), HiddenStyle.shown("", other));
        Component translated = Component.text("intact ").append(Component.translatable("item.minecraft.stick", "Bâton"));
        assertEquals("intact " + ItemText.plain(translated.children().getFirst()), HiddenStyle.shown("", translated));
        assertEquals("Hache", HiddenStyle.typed(null, null, "Hache"), "pas de nom avant");
        assertNull(HiddenStyle.shown(null, null));
        assertEquals("", HiddenStyle.shown("", Component.empty()), "ligne vide");
    }
}
