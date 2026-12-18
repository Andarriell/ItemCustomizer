package fr.andariell.itemcustomizer.gui;

import org.bukkit.Material;

import java.util.Map;

/**
 * Icône de chaque attribut de Minecraft 26.2 : un item différent pour chacun, vu par tout le monde. Quand un effet de potion veut
 * dire la même chose, qui a chargé un pack avec les icônes d'effets voit celle-ci à la place.
 */
final class AttributeIcons {

    /** @param effect effet de potion équivalent (identifiant sans « minecraft: »), ou null */
    record Look(Material item, String effect) {
    }

    /** Attribut ajouté par une version plus récente. */
    private static final Look UNKNOWN = new Look(Material.EXPERIENCE_BOTTLE, null);

    static final Map<String, Look> LOOKS = Map.ofEntries(
            // Combat
            look("attack_damage", Material.IRON_SWORD, "strength"),
            look("attack_speed", Material.GOLDEN_SWORD, null),
            look("attack_knockback", Material.PISTON, null),
            look("sweeping_damage_ratio", Material.DIAMOND_SWORD, null),
            look("entity_interaction_range", Material.LEAD, null),
            // Défense et santé
            look("armor", Material.IRON_CHESTPLATE, null),
            look("armor_toughness", Material.DIAMOND_CHESTPLATE, "resistance"),
            look("knockback_resistance", Material.NETHERITE_CHESTPLATE, null),
            look("explosion_knockback_resistance", Material.TNT, null),
            look("max_health", Material.GOLDEN_APPLE, "health_boost"),
            look("max_absorption", Material.TOTEM_OF_UNDYING, "absorption"),
            look("burning_time", Material.BLAZE_POWDER, null),
            look("luck", Material.RABBIT_FOOT, "luck"),
            // Déplacement
            look("movement_speed", Material.SUGAR, "speed"),
            look("movement_efficiency", Material.SOUL_SAND, null),
            look("sneaking_speed", Material.CHAINMAIL_LEGGINGS, null),
            look("jump_strength", Material.RABBIT_HIDE, "jump_boost"),
            look("step_height", Material.OAK_STAIRS, null),
            look("flying_speed", Material.ELYTRA, null),
            look("gravity", Material.ANVIL, null),
            look("safe_fall_distance", Material.FEATHER, "slow_falling"),
            look("fall_damage_multiplier", Material.POINTED_DRIPSTONE, null),
            look("air_drag_modifier", Material.PHANTOM_MEMBRANE, null),
            look("friction_modifier", Material.BLUE_ICE, null),
            look("bounciness", Material.SLIME_BLOCK, null),
            look("scale", Material.ARMOR_STAND, null),
            // Eau
            look("oxygen_bonus", Material.TURTLE_HELMET, "water_breathing"),
            look("water_movement_efficiency", Material.NAUTILUS_SHELL, "dolphins_grace"),
            look("submerged_mining_speed", Material.CONDUIT, "conduit_power"),
            // Blocs
            look("block_break_speed", Material.GOLDEN_PICKAXE, "haste"),
            look("mining_efficiency", Material.DIAMOND_PICKAXE, null),
            look("block_interaction_range", Material.SPYGLASS, null),
            // Monstres et animaux
            look("follow_range", Material.SPIDER_EYE, null),
            look("tempt_range", Material.CARROT_ON_A_STICK, null),
            look("spawn_reinforcements", Material.ZOMBIE_SPAWN_EGG, null),
            // Affichage
            look("camera_distance", Material.ENDER_EYE, null),
            look("name_tag_distance", Material.NAME_TAG, null),
            look("below_name_distance", Material.OAK_SIGN, null),
            look("waypoint_transmit_range", Material.BEACON, null),
            look("waypoint_receive_range", Material.COMPASS, null));

    private AttributeIcons() {
    }

    private static Map.Entry<String, Look> look(String attribute, Material item, String effect) {
        return Map.entry(attribute, new Look(item, effect));
    }

    static Look of(String attribute) {
        return LOOKS.getOrDefault(attribute, UNKNOWN);
    }
}
