package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.brewing.RecipePapers;
import fr.andariell.itemcustomizer.brewing.RecipePapers.Damage;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Indices d'une recette pour les joueurs : un papier de BreweryRecipes, plus ou moins abîmé, montré tel quel avant d'être
 * pris ou donné. Le tirage affiché est celui qui sera donné ; il ne change que si l'on touche à un réglage.
 */
final class RecipeHintMenu extends RecipeEditMenu {

    private static final int KIND = 11, DAMAGE = 13, STRENGTH = 15, PAPER = 22, ROLL = 24, TAKE = 38, GIVE = 40, BOOK = 42,
            INFO = 49;
    private static final int DEFAULT_STRENGTH = 60;

    /** Papier lisible, ou gribouillis dont le contenu reste caché jusqu'au clic droit du joueur. */
    private boolean readable = true;
    private Damage damage = Damage.UNCERTAIN;
    private int strength = DEFAULT_STRENGTH;
    /** Le tirage affiché ; null : à refaire. */
    private ItemStack paper;

    RecipeHintMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, Runnable back) {
        super(plugin, player, draft, "<dark_aqua><bold>Indices : " + Msg.escape(draft.recipe().id()), back);
    }

    @Override
    protected void draw() {
        resumeButton();
        RecipePapers papers = desk().papers();
        if (papers == null || !papers.knows(recipe.id())) { // remise en test ou supprimée depuis l'ouverture du menu
            button(PAPER, Icons.of(Material.BARRIER, "<red><bold>Pas d'indice pour cette recette",
                    "<gray>BreweryRecipes ne la connaît pas (ou plus) :",
                    "<gray>elle doit être appliquée et ouverte aux",
                    "<gray>joueurs."), null);
            return;
        }
        if (paper == null) paper = readable ? papers.readable(recipe.id(), damage, strength) : papers.sealed(recipe.id(), damage);
        drawSettings();
        drawPaper();
        button(BOOK, Icons.of(Material.WRITTEN_BOOK, "<gold><bold>Livre de recettes",
                "<gray>Les papiers s'y rangent. Chaque joueur",
                "<gray>y retrouve les recettes qu'il a trouvées.",
                "",
                "<yellow>Clic gauche <gray>: en prendre 1",
                "<yellow>Clic droit <gray>: donner à un joueur"), c -> {
            if (c.isRightClick()) give("le livre de recettes", papers::book);
            else take(papers.book());
        });
        button(INFO, info(papers.redeemOnRightClick()), null);
    }

    private void drawSettings() {
        button(KIND, readable
                ? Icons.of(Material.PAPER, "<white><bold>Papier lisible",
                "<gray>Le joueur lit l'indice sur le papier.",
                "",
                "<yellow>Clic : passer au gribouillis (contenu caché)")
                : Icons.of(Material.MAP, "<white><bold>Gribouillis",
                "<gray>Rien n'est lisible sur le papier : le joueur",
                "<gray>découvre l'indice dans son livre, avec un",
                "<gray>clic droit.",
                "",
                "<yellow>Clic : passer au papier lisible"), c -> {
            readable = !readable;
            reroll();
        });

        List<String> lore = new ArrayList<>();
        for (Damage d : Damage.values()) lore.add((d == damage ? "<white>▶ " : "<dark_gray>   ") + label(d));
        lore.addAll(List.of("", "<gray>" + help(damage), "", "<yellow>Clic gauche <gray>: suivant", "<yellow>Clic droit <gray>: précédent"));
        button(DAMAGE, Icons.of(Material.SHEARS, "<white><bold>État : " + label(damage), lore), c -> {
            damage = Damage.values()[Math.floorMod(damage.ordinal() + (c.isRightClick() ? -1 : 1), Damage.values().length)];
            reroll();
        });

        if (damage == Damage.NONE) return;
        if (!readable) {
            button(STRENGTH, Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Force des dégâts",
                    "<gray>Tirée au sort entre 50 et 100 % quand le",
                    "<gray>joueur découvre l'indice."), null);
            return;
        }
        button(STRENGTH, Icons.of(Material.FLINT, "<white><bold>Force des dégâts : " + strength + " %",
                "<gray>Plus c'est haut, moins le papier en dit.",
                "<gray>Trop bas, il sort complet : regarde",
                "<gray>l'aperçu avant de le donner.",
                "",
                "<yellow>Clic : régler"), c -> adjust("<dark_aqua><bold>Force des dégâts", List.of(ValueMenu.field("Force",
                Material.FLINT, 1, 100, v -> v + " %", 1, 10).value(strength)), v -> {
            strength = (int) v[0];
            paper = null;
            return true;
        }));
    }

    private void drawPaper() {
        if (paper == null) {
            button(PAPER, Icons.of(Material.BARRIER, "<red><bold>Papier impossible à fabriquer",
                    "<gray>La raison est dans la console."), null);
            return;
        }
        button(PAPER, paper.clone(), null);
        if (damage != Damage.NONE && readable) {
            button(ROLL, Icons.of(Material.ENDER_EYE, "<light_purple><bold>Autre tirage",
                    "<gray>Abîme d'autres passages du papier.",
                    "",
                    "<yellow>Clic : tirer au sort"), c -> reroll());
        }
        button(TAKE, Icons.of(Material.CHEST, "<green><bold>Prendre ce papier",
                "<gray>Le papier montré juste au-dessus.",
                "",
                "<yellow>Clic : en prendre 1"), c -> take(paper));
        button(GIVE, Icons.of(Material.PLAYER_HEAD, "<aqua><bold>Donner à un joueur",
                "<gray>À un joueur ou à tous. Tous reçoivent",
                "<gray>le même : pour des papiers différents",
                "<gray>qui se complètent, donne-les un par un",
                "<gray>avec « Autre tirage » entre deux.",
                "",
                "<yellow>Clic : choisir"), c -> {
            ItemStack chosen = paper;
            give("ce papier", () -> chosen);
        });
    }

    private static ItemStack info(boolean rightClick) {
        List<String> lore = new ArrayList<>(List.of("<white>Papier lisible :"));
        if (rightClick) {
            lore.add("<gray>clic droit avec, il entre dans son livre.");
        } else {
            lore.addAll(List.of("<gray>papier + livre de recettes dans un établi.",
                    "<dark_gray>Pour le clic droit : redeem-on-right-click: true",
                    "<dark_gray>dans plugins/BreweryRecipes/config.yml."));
        }
        lore.addAll(List.of("<white>Gribouillis :", "<gray>clic droit avec, toujours.", "",
                "<gray>Des papiers différents d'une même recette",
                "<gray>se complètent dans le livre."));
        return Icons.of(Material.BOOK, "<gold><bold>Comment les joueurs s'en servent", lore);
    }

    private static String label(Damage d) {
        return switch (d) {
            case NONE -> "Complet";
            case ENCRYPTED -> "Codé";
            case UNCERTAIN -> "Incertain";
            case DRUNK -> "Écrit ivre";
        };
    }

    private static String help(Damage d) {
        return switch (d) {
            case NONE -> "Toute la recette, sans rien de caché.";
            case ENCRYPTED -> "Des passages illisibles ou effacés.";
            case UNCERTAIN -> "Des « ? », des ratures, des chiffres faux.";
            case DRUNK -> "Des mots déformés, des chiffres faux.";
        };
    }

    /** Refait le papier affiché : réglage changé, « Autre tirage », ou recettes rechargées. */
    void reroll() {
        paper = null;
        refresh();
    }

    /** Vrai si un papier de cette recette sert encore à quelque chose ; sinon le menu l'explique. */
    private boolean known() {
        RecipePapers papers = desk().papers();
        if (papers != null && papers.knows(recipe.id())) return true;
        refresh();
        return false;
    }

    private void take(ItemStack item) {
        if (!plugin.editor().allowed(player) || !known()) return;
        if (item != null && !item.isEmpty()) plugin.library().receive(player, item, 1);
        refresh();
    }

    /** Choix du joueur, puis le don ; {@code item} est fabriqué au dernier moment. */
    private void give(String what, Supplier<ItemStack> item) {
        Pickers.player(player, "<dark_aqua><bold>Donner " + what + " à…", true, name -> {
            if (name != null) {
                giveTo(name, item);
                open();
                return;
            }
            ask(Question.word("Donner " + what, "Pseudo", null,
                    "<yellow>Un joueur connecté, ou un sélecteur comme <white>@a</white>."), text -> giveTo(text.strip(), item));
        }, this::open);
    }

    /** False si rien n'a été donné (raison déjà dite). */
    private boolean giveTo(String target, Supplier<ItemStack> item) {
        if (!available() || !known()) return false;
        ItemStack given = item.get();
        return given != null && !given.isEmpty() && plugin.library().giveItem(player, target, given);
    }
}
