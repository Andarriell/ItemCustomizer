package fr.andariell.itemcustomizer.gui;

import com.destroystokyo.paper.profile.ProfileProperty;
import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.HeadTextures;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.regex.Pattern;

/**
 * Tête personnalisée : celle d'un joueur (par son pseudo) ou une texture des sites de têtes (empreinte, adresse ou
 * valeur base64, voir {@link HeadTextures}). Réservé aux têtes de joueur : c'est le seul item qui affiche un profil.
 */
final class HeadMenu extends EditorMenu {

    private static final int PLAYER = 20, TEXTURE = 22, RESET = 24, INFO = 49;
    private static final Pattern PSEUDO = Pattern.compile("[A-Za-z0-9_]{3,16}");

    HeadMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Tête personnalisée");
    }

    static boolean applies(ItemStack item) {
        return item.getType() == Material.PLAYER_HEAD;
    }

    /** Tête d'un joueur, par son pseudo (le client suit son skin s'il en change). */
    private boolean setPlayerHead(String raw) {
        String name = raw.strip();
        if (!PSEUDO.matcher(name).matches()) {
            return invalid("un pseudo Minecraft (lettres, chiffres et _, 3 à 16 caractères)");
        }
        return plugin.editor().apply(target, it -> {
            it.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile().name(name).build());
            return true;
        });
    }

    @Override
    protected void draw(ItemStack item) {
        ResolvableProfile profile = item.getData(DataComponentTypes.PROFILE);
        String now;
        if (profile == null) now = "<dark_gray>tête par défaut";
        else if (profile.name() != null) now = "<white>" + Msg.escape(profile.name());
        else now = "<white>texture personnalisée";

        button(PLAYER, Icons.of(Material.PLAYER_HEAD, "<white><bold>Tête d'un joueur",
                "<gray>Le visage d'un joueur, par son pseudo.",
                "<gray>Suit son skin s'il en change.",
                "",
                "<yellow>Clic : choisir le joueur"), c -> Pickers.player(player, "<dark_aqua><bold>Tête de quel joueur ?",
                false, name -> {
                    if (name != null) {
                        if (setPlayerHead(name)) open();
                        return;
                    }
                    ask(Question.word("Tête d'un joueur", "Pseudo", profile != null ? profile.name() : null,
                            "<yellow>3 à 16 caractères."), this::setPlayerHead);
                }, this::open));

        button(TEXTURE, Icons.of(Material.PAINTING, "<white><bold>Texture",
                "<gray>Une tête des sites de têtes : colle",
                "<gray>sa valeur (base64), son adresse",
                "<gray>textures.minecraft.net ou son empreinte.",
                "<dark_gray>Seule la texture est gardée.",
                "",
                "<yellow>Clic : coller la texture"), c -> ask(Question.word("Texture de la tête", "Valeur, adresse ou empreinte", null,
                "<yellow>Colle ce que donne le site de têtes : valeur (base64), adresse textures.minecraft.net ou empreinte.")
                .withMaxLength(HeadTextures.MAX_INPUT), text -> {
            String hash = HeadTextures.hash(text);
            if (hash == null) {
                return invalid("une texture de tête (valeur base64, adresse textures.minecraft.net ou empreinte hexadécimale)");
            }
            return plugin.editor().apply(target, it -> {
                it.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile()
                        .uuid(HeadTextures.id(hash))
                        .addProperty(new ProfileProperty("textures", HeadTextures.value(hash)))
                        .build());
                return true;
            });
        }));

        if (profile != null) {
            button(RESET, Icons.of(Material.SKELETON_SKULL, "<white><bold>Tête par défaut", "", "<yellow>Clic : retirer"),
                    c -> edit(it -> {
                        it.resetData(DataComponentTypes.PROFILE);
                        return true;
                    }));
        }

        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Tête personnalisée", "<gray>Actuelle : " + now), null);
    }
}
