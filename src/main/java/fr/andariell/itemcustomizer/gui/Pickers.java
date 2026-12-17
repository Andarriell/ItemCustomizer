package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Menus de choix partagés par plusieurs éditeurs (effets de potion, sons...). */
final class Pickers {

    private Pickers() {
    }

    private record SoundChoice(String key, String name, Material icon) {
    }

    /**
     * Sons proposés sans saisie : ceux qui servent le plus pour des items de RP ou de récompense. Les autres (packs de
     * ressources compris) restent accessibles par « Autre son ».
     */
    private static final List<SoundChoice> SOUNDS = List.of(
            new SoundChoice("entity.player.levelup", "Niveau gagné", Material.EXPERIENCE_BOTTLE),
            new SoundChoice("entity.experience_orb.pickup", "Orbe d'expérience", Material.LIME_DYE),
            new SoundChoice("ui.toast.challenge_complete", "Défi réussi", Material.NETHER_STAR),
            new SoundChoice("block.note_block.pling", "Note : pling", Material.NOTE_BLOCK),
            new SoundChoice("block.note_block.bell", "Note : clochette", Material.GOLD_BLOCK),
            new SoundChoice("block.note_block.chime", "Note : carillon", Material.PACKED_ICE),
            new SoundChoice("block.note_block.harp", "Note : harpe", Material.JUKEBOX),
            new SoundChoice("block.bell.use", "Cloche", Material.BELL),
            new SoundChoice("block.amethyst_block.chime", "Améthyste", Material.AMETHYST_CLUSTER),
            new SoundChoice("block.enchantment_table.use", "Enchantement", Material.ENCHANTING_TABLE),
            new SoundChoice("block.beacon.activate", "Balise", Material.BEACON),
            new SoundChoice("block.conduit.activate", "Conduit", Material.CONDUIT),
            new SoundChoice("block.portal.trigger", "Portail du Nether", Material.OBSIDIAN),
            new SoundChoice("block.respawn_anchor.charge", "Ancre de réapparition", Material.RESPAWN_ANCHOR),
            new SoundChoice("entity.enderman.teleport", "Téléportation", Material.ENDER_PEARL),
            new SoundChoice("item.totem.use", "Totem", Material.TOTEM_OF_UNDYING),
            new SoundChoice("entity.zombie_villager.cure", "Guérison", Material.GOLDEN_APPLE),
            new SoundChoice("entity.firework_rocket.launch", "Feu d'artifice", Material.FIREWORK_ROCKET),
            new SoundChoice("entity.firework_rocket.twinkle", "Scintillement", Material.FIREWORK_STAR),
            new SoundChoice("entity.generic.explode", "Explosion", Material.TNT),
            new SoundChoice("entity.lightning_bolt.thunder", "Tonnerre", Material.LIGHTNING_ROD),
            new SoundChoice("item.trident.thunder", "Trident : orage", Material.TRIDENT),
            new SoundChoice("entity.ender_dragon.growl", "Rugissement du dragon", Material.DRAGON_HEAD),
            new SoundChoice("entity.wither.spawn", "Apparition du Wither", Material.WITHER_SKELETON_SKULL),
            new SoundChoice("entity.evoker.cast_spell", "Sort", Material.ENCHANTED_BOOK),
            new SoundChoice("entity.blaze.shoot", "Boule de feu", Material.FIRE_CHARGE),
            new SoundChoice("event.raid.horn", "Corne de raid", Material.WHITE_BANNER),
            new SoundChoice("item.goat_horn.sound.0", "Corne de chèvre", Material.GOAT_HORN),
            new SoundChoice("item.armor.equip_netherite", "Armure", Material.NETHERITE_CHESTPLATE),
            new SoundChoice("block.anvil.use", "Enclume", Material.ANVIL),
            new SoundChoice("block.chest.open", "Coffre", Material.CHEST),
            new SoundChoice("entity.item.pickup", "Ramassage", Material.HOPPER),
            new SoundChoice("entity.villager.yes", "Villageois : oui", Material.EMERALD),
            new SoundChoice("entity.villager.no", "Villageois : non", Material.REDSTONE),
            new SoundChoice("entity.cat.ambient", "Chat", Material.STRING),
            new SoundChoice("ambient.cave", "Ambiance de grotte", Material.STONE));

    /**
     * Choix d'un joueur connecté, par sa tête (seulement ceux que {@code viewer} peut voir : un joueur caché par un
     * plugin de vanish n'apparaît pas). {@code all} ajoute « Tous les joueurs connectés » (valeur « @a »).
     * {@code onPick} reçoit null pour « Autre joueur » (pseudo à écrire dans le chat).
     */
    static void player(Player viewer, String title, boolean all, Consumer<String> onPick,
                       Runnable onBack) {
        List<Player> online = Bukkit.getOnlinePlayers().stream()
                .filter(viewer::canSee)
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .map(p -> (Player) p)
                .toList();
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        if (all) {
            options.add(new PickerMenu.Option<>(Icons.of(Material.BEACON, "<gold><bold>Tous les joueurs connectés",
                    "<gray>" + online.size() + " joueur(s) en ce moment.", "", "<yellow>Clic : choisir"), "@a"));
        }
        for (Player p : online) {
            ItemStack head = Icons.of(Material.PLAYER_HEAD, "<white>" + Msg.escape(p.getName()), "", "<yellow>Clic : choisir");
            // Profil déjà connu du serveur (skin compris) : aucune requête vers Mojang.
            head.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile(p.getPlayerProfile()));
            options.add(new PickerMenu.Option<>(head, p.getName()));
        }
        options.add(new PickerMenu.Option<>(Icons.of(Material.NAME_TAG, "<white><bold>Autre joueur",
                "<gray>Un joueur absent, ou un sélecteur.", "", "<yellow>Clic : écrire dans le chat"), null));
        new PickerMenu<>(viewer, title, options, onPick, onBack).open();
    }

    /** Choix d'un son de la liste ; {@code onPick} reçoit null pour « Autre son ». */
    static void sound(Player player, Consumer<Key> onPick, Runnable onBack) {
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
        List<PickerMenu.Option<Key>> options = new ArrayList<>();
        for (SoundChoice s : SOUNDS) {
            Key key = Key.key(s.key());
            if (registry.get(key) == null) continue; // retiré d'une version de Minecraft : on ne propose pas un son muet
            options.add(new PickerMenu.Option<>(Icons.of(s.icon(), "<white>" + s.name(), "<dark_gray>" + s.key(), "",
                    "<yellow>Clic : choisir (volume et hauteur ensuite)"), key));
        }
        options.add(new PickerMenu.Option<>(Icons.of(Material.NAME_TAG, "<white><bold>Autre son",
                "<gray>N'importe quel son de Minecraft ou", "<gray>d'un pack de ressources, par son",
                "<gray>identifiant.", "", "<yellow>Clic : écrire dans le chat"), null));
        new PickerMenu<>(player, "<dark_aqua><bold>Choisir un son", options, onPick, onBack).open();
    }

    /** Nom d'un effet, traduit par le client du joueur et dans la couleur de l'effet. */
    static Component effectName(PotionEffectType type) {
        return Component.translatable(type.translationKey()).color(TextColor.color(type.getColor().asRGB()));
    }

    static void effect(Player player, Consumer<PotionEffectType> onPick, Runnable onBack) {
        List<PickerMenu.Option<PotionEffectType>> options = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).stream()
                .sorted(Comparator.comparing(t -> t.getKey().asString()))
                .forEach(t -> {
                    ItemStack icon = Icons.of(Material.POTION, effectName(t), List.of(
                            Msg.item("<dark_gray>" + t.getKey().asString()),
                            Component.empty(),
                            Component.text("Clic : choisir", NamedTextColor.YELLOW)));
                    options.add(new PickerMenu.Option<>(icon, t));
                });
        new PickerMenu<>(player, "<dark_aqua><bold>Choisir un effet", options, onPick, onBack).open();
    }
}
