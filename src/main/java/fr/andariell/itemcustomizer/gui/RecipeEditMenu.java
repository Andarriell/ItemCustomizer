package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.RecipeDesk;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextStyle;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Base des menus qui règlent la recette en cours d'un joueur. Rien n'est écrit dans recipes.yml avant « Enregistrer » ;
 * si le joueur ouvre une autre recette, un menu ou une question restés sur l'ancienne ne font plus rien.
 */
abstract class RecipeEditMenu extends ButtonMenu {

    protected final RecipeDraft draft;
    protected final BrewRecipe recipe;
    private final Runnable back;

    RecipeEditMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, String title, Runnable back) {
        super(plugin, player, title);
        this.draft = draft;
        this.recipe = draft.recipe();
        this.back = back;
    }

    protected final RecipeDesk desk() {
        return plugin.recipes();
    }

    @Override
    protected boolean available() {
        return desk().draft(player) == draft && desk().brewery() != null;
    }

    @Override
    protected final void explainGone() {
        if (desk().allowed(player)) {
            plugin.msg().send(player, "<red>Cette recette n'est plus en cours d'édition. <gray>Rouvre <white>"
                    + plugin.msg().command() + " recettes</white>.");
        }
    }

    @Override
    protected ItemStack preview() {
        return BrewIcons.preview(recipe, Grade.EXCELLENT);
    }

    @Override
    protected final Runnable onBack() {
        return back;
    }

    /**
     * Texte saisi, prêt pour le fichier, ou null (message envoyé) s'il contient une balise interactive :
     * TheBrewingProject la rendrait cliquable pour tous ceux qui boivent.
     */
    protected final String text(String raw) {
        String source = ItemText.source(raw);
        if (source == null) invalid("pas de balise de clic, de survol ou d'insertion dans une recette");
        return source;
    }

    /**
     * Menu de style (couleur, dégradé, gras...) d'un texte de la recette. {@code get} rend null si le texte n'existe
     * plus ; {@code set} l'écrit. {@code name} : le nom de la boisson, sinon une ligne de description.
     */
    protected final void style(String title, boolean name, Supplier<String> get, Consumer<String> set) {
        new TextStyleMenu(plugin, player, title, name, new TextStyleMenu.Subject() {
            @Override
            public boolean available() {
                return RecipeEditMenu.this.available();
            }

            @Override
            public void explainGone() {
                RecipeEditMenu.this.explainGone();
            }

            @Override
            public ItemStack preview() {
                return RecipeEditMenu.this.preview();
            }

            @Override
            public TextEditor.Styled style() {
                String source = get.get();
                if (source == null || source.isBlank()) return null;
                Component text = ItemText.parse(source);
                TextStyle exact = TextStyle.read(source, ItemText.plain(text));
                return exact != null ? new TextEditor.Styled(exact, true)
                        : new TextEditor.Styled(TextStyle.guess(text), false);
            }

            @Override
            public String plain() {
                return ItemText.plain(ItemText.parse(get.get()));
            }

            @Override
            public TextColor base() {
                return name ? NamedTextColor.WHITE : NamedTextColor.DARK_PURPLE;
            }

            @Override
            public boolean apply(UnaryOperator<TextStyle> change) {
                set.accept(change.apply(style().style()).apply(plain()));
                return true;
            }

            @Override
            public Runnable back() {
                return RecipeEditMenu.this::open;
            }
        }).open();
    }

    /** Texte de la recette affiché tel qu'il sera vu, après {@code label}. */
    protected static Component shown(String label, String source) {
        return source == null || source.isBlank() ? Msg.item(label + "<dark_gray>(aucun)")
                : Msg.item(label + "<t>", Msg.ph("t", ItemText.parse(source)));
    }
}
