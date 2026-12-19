package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.AllowedCommands;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.action.ItemBehavior.Trigger;
import fr.andariell.itemcustomizer.action.ItemBehavior.Type;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Actions de l'item : quand (clic droit ou gauche, en frappant, en éliminant, en mangeant) et quoi (message, son,
 * effet, particules, commandes). Les réglages (recharge, utilisations, blocage de l'usage normal) s'appliquent à
 * l'ensemble. Toute écriture passe par ActionEditor (signature et permissions).
 */
final class ActionsMenu extends EditorMenu {

    private static final int ADD = 10, COOLDOWN = 12, USES = 13, BLOCK = 14, CLEAR = 16, STATUS = 49;
    private static final int[] LIST_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42};
    static final double MAX_COOLDOWN = 86_400;
    static final int MAX_USES = 10_000, MAX_PARTICLES = 200;
    private static final int MAX_SHOWN_COMMANDS = 10;
    /** Proposées dans la fenêtre de commande, parmi celles que le serveur permet. */
    private static final List<String> COMMAND_EXAMPLES = List.of("give {joueur} diamond 3", "spawn {joueur}",
            "effect give {joueur} speed 30", "xp add {joueur} 5 levels");

    ActionsMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Actions");
    }

    @Override
    protected void draw(ItemStack item) {
        ActionStore store = plugin.actions().store();
        ActionStore.Read read = store.read(item);
        ItemBehavior actions = read.status() == ActionStore.Status.VALID ? read.behavior() : ItemBehavior.empty();
        ItemStack problem = Icons.behaviorProblem(store.available(), read.status());
        button(STATUS, problem != null ? problem : statusIcon(), null);

        boolean full = actions.actions().size() >= ItemBehavior.MAX_ACTIONS;
        button(ADD, Icons.of(Material.BLAZE_ROD, "<white><bold>Ajouter une action",
                "<gray>Actions : <white>" + actions.actions().size() + "/" + ItemBehavior.MAX_ACTIONS,
                "<gray>Choisis quand (clic, coup, élimination,",
                "<gray>repas), puis quoi. Exécutées dans l'ordre.",
                "",
                full ? "<red>Nombre maximal atteint." : "<yellow>Clic : choisir"), full ? null : c -> pickTrigger());

        button(COOLDOWN, Icons.of(Material.CLOCK, "<white><bold>Temps de recharge",
                "<gray>Actuel : " + (actions.cooldown() > 0 ? "<white>" + Values.time(actions.cooldown()) : "<dark_gray>aucun"),
                "<gray>Commun à tous les déclencheurs, gardé",
                "<gray>à la déconnexion et partagé par toutes",
                "<gray>les copies de l'item.",
                "<dark_gray>L'équipe en créatif essaie sans recharge.",
                "",
                "<yellow>Clic gauche <gray>: régler",
                "<yellow>Clic droit <gray>: aucun"), c -> {
            if (c.isRightClick()) {
                change(a -> a.withCooldown(0));
            } else {
                // En dixièmes de seconde : 0,5 s reste possible sans saisie.
                adjust("<dark_aqua><bold>Temps de recharge", List.of(ValueMenu.field("Temps de recharge", Material.CLOCK,
                                1, Math.round(MAX_COOLDOWN * 10), v -> Values.time(v / 10.0), 10, 600, 36_000)
                        .special(0, "Aucun", Material.BARRIER, 50)
                        .value(Math.round(actions.cooldown() * 10))),
                        v -> plugin.actions().change(target, a -> a.withCooldown(v[0] / 10.0)));
            }
        });

        button(USES, Icons.of(Material.FLINT, "<white><bold>Utilisations",
                "<gray>Actuel : " + (actions.maxUses() > 0 ? "<white>" + actions.maxUses() + " par item" : "<dark_gray>illimité"),
                "<gray>À la dernière, l'item est consommé",
                "<gray>(un de la pile). Un repas ne compte",
                "<gray>pas : l'item disparaît de lui-même.",
                "",
                "<yellow>Clic gauche <gray>: régler",
                "<yellow>Clic droit <gray>: illimité"), c -> {
            if (c.isRightClick()) {
                change(a -> a.withMaxUses(0));
            } else {
                adjust("<dark_aqua><bold>Utilisations", List.of(ValueMenu.field("Utilisations par item", Material.FLINT,
                                1, MAX_USES, String::valueOf, 1, 10, 100)
                        .special(0, "Illimité", Material.ENDER_EYE, 1)
                        .value(actions.maxUses())),
                        v -> plugin.actions().change(target, a -> a.withMaxUses((int) v[0])));
            }
        });

        button(BLOCK, Icons.glow(Icons.of(Material.STRUCTURE_VOID, "<white><bold>Bloquer l'usage normal",
                "<gray>Actuel : " + Icons.onOff(actions.blockUse()),
                "<gray>Si l'item a des actions au clic droit :",
                "<gray>empêche alors de poser le bloc, manger,",
                "<gray>lancer... avec ce clic.",
                "",
                "<yellow>Clic : activer / désactiver"), actions.blockUse()), c -> change(a -> a.withBlockUse(!a.blockUse())));

        if (!actions.actions().isEmpty() || actions.cooldown() > 0 || actions.maxUses() > 0) {
            button(CLEAR, Icons.of(Material.LAVA_BUCKET, "<red><bold>Tout retirer",
                    "<gray>Actions et réglages (les protections",
                    "<gray>et effets passifs restent).",
                    "",
                    "<yellow>Maj + clic : confirmer"), c -> {
                if (c.isShiftClick()) change(a -> a.withActions(List.of()).withCooldown(0).withMaxUses(0).withBlockUse(true));
            });
        }

        List<Action> list = actions.actions();
        for (int i = 0; i < list.size() && i < LIST_SLOTS.length; i++) {
            Action a = list.get(i);
            int index = i;
            button(LIST_SLOTS[i], actionIcon(a, i), c -> {
                if (c.isShiftClick()) {
                    change(editList(index, a, next -> next.remove(index)));
                } else if (c.isRightClick() && a.type().command) {
                    askCommand(a.trigger(), a.value(), null, cmd -> plugin.actions().change(target,
                            editList(index, a, next -> next.set(index, new Action(a.trigger(), Type.COMMANDE, cmd)))), this::open);
                } else if (c.isLeftClick() && index > 0) {
                    change(editList(index, a, next -> next.add(index - 1, next.remove(index))));
                }
            });
        }
    }

    private ItemStack statusIcon() {
        return Icons.of(Material.BOOK, "<gold><bold>Actions",
                "<gray>Signées par le serveur : un joueur ne",
                "<gray>peut pas fabriquer un item avec ses",
                "<gray>propres actions, même en créatif.",
                "",
                "<gray>Variables : <white>{joueur}</white> = pseudo,",
                "<white>{cible}</white> = joueur frappé ou éliminé",
                "<gray>(UUID pour une créature, utilisable",
                "<gray>dans une commande), <white>{cible_nom}</white> =",
                "<gray>son nom (messages seulement).");
    }

    /** Modifie la liste des actions, si {@code a} y est toujours à la place où le menu l'a montrée. */
    private Function<ItemBehavior, ItemBehavior> editList(int index, Action a, Consumer<List<Action>> edit) {
        return cur -> {
            if (index >= cur.actions().size() || !cur.actions().get(index).equals(a)) {
                invalid("les actions de l'item ont changé entre-temps, recommence");
                return null;
            }
            List<Action> next = new ArrayList<>(cur.actions());
            edit.accept(next);
            return cur.withActions(next);
        };
    }

    private void change(Function<ItemBehavior, ItemBehavior> f) {
        plugin.actions().change(target, f);
        refresh();
    }

    private static Material triggerIcon(Trigger t) {
        return switch (t) {
            case CLIC_DROIT -> Material.BLAZE_ROD;
            case CLIC_GAUCHE -> Material.FEATHER;
            case FRAPPE -> Material.IRON_SWORD;
            case ELIMINATION -> Material.SKELETON_SKULL;
            case CONSOMMATION -> Material.COOKED_BEEF;
        };
    }

    private ItemStack actionIcon(Action a, int i) {
        Material icon = switch (a.type()) {
            case MESSAGE -> Material.OAK_SIGN;
            case SON -> Material.NOTE_BLOCK;
            case EFFET -> Material.POTION;
            case PARTICULES -> Material.FIREWORK_STAR;
            case COMMANDE -> Material.COMMAND_BLOCK;
            case COMMANDE_JOUEUR -> Material.CHAIN_COMMAND_BLOCK;
        };
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.item("<aqua>" + a.trigger().label));
        lore.add(a.type() == Type.MESSAGE ? ItemText.parse(a.value()) : Msg.item("<white><v>", Msg.ph("v", a.value())));
        if (!plugin.actions().allowed().allows(a)) {
            boolean retired = a.type() == Type.COMMANDE_JOUEUR;
            lore.add(Msg.item(retired ? "<red>Ce type de commande n'existe plus :" : "<red>Commande non permise sur ce serveur :"));
            lore.add(Msg.item("<red>l'item ne fait rien à ce déclencheur."));
            if (retired) lore.add(Msg.item("<gray>À refaire en « Commande console », avec {joueur}."));
        }
        lore.add(Component.empty());
        if (i > 0) lore.add(Msg.item("<yellow>Clic gauche <gray>: monter d'un cran"));
        if (a.type() == Type.COMMANDE) lore.add(Msg.item("<yellow>Clic droit <gray>: modifier la commande"));
        if (a.type() == Type.COMMANDE_JOUEUR) lore.add(Msg.item("<yellow>Clic droit <gray>: refaire en commande console"));
        lore.add(Msg.item("<yellow>Maj + clic <gray>: retirer"));
        ItemStack it = Icons.of(icon, Msg.item("<gold>" + (i + 1) + ". " + typeName(a.type())), lore);
        return Icons.numbered(it, i + 1);
    }

    private static String typeName(Type t) {
        return switch (t) {
            case MESSAGE -> "Message";
            case SON -> "Son";
            case EFFET -> "Effet";
            case PARTICULES -> "Particules";
            case COMMANDE -> "Commande console";
            case COMMANDE_JOUEUR -> "Commande du joueur";
        };
    }

    // ------------------------------------------------------------------ ajout : quand, puis quoi

    private void pickTrigger() {
        List<PickerMenu.Option<Trigger>> options = new ArrayList<>();
        for (Trigger t : Trigger.values()) {
            String hint = switch (t) {
                case CLIC_DROIT -> "Avec l'item en main.";
                case CLIC_GAUCHE -> "Dans le vide ou sur un bloc.";
                case FRAPPE -> "Coup au corps à corps (pas les flèches).";
                case ELIMINATION -> "Créature ou joueur tué avec l'item.";
                case CONSOMMATION -> "L'item doit être mangeable (Composants).";
            };
            options.add(new PickerMenu.Option<>(Icons.of(triggerIcon(t), "<white>" + t.label,
                    "<gray>" + hint, "", "<yellow>Clic : choisir"), t));
        }
        new PickerMenu<>(player, "<dark_aqua><bold>Quand ?", options, this::pickType, this::open).open();
    }

    private void pickType(Trigger trigger) {
        List<PickerMenu.Option<Type>> options = new ArrayList<>();
        options.add(new PickerMenu.Option<>(Icons.of(Material.OAK_SIGN, "<white>Message",
                "<gray>Texte en couleur envoyé au joueur.", "", "<yellow>Clic : choisir"), Type.MESSAGE));
        options.add(new PickerMenu.Option<>(Icons.of(Material.NOTE_BLOCK, "<white>Son",
                "<gray>Joué autour du joueur.", "", "<yellow>Clic : choisir"), Type.SON));
        options.add(new PickerMenu.Option<>(Icons.of(Material.POTION, "<white>Effet",
                "<gray>Effet de potion pour le joueur.", "", "<yellow>Clic : choisir"), Type.EFFET));
        options.add(new PickerMenu.Option<>(Icons.of(Material.FIREWORK_STAR, "<white>Particules",
                "<gray>Autour du joueur.", "", "<yellow>Clic : choisir"), Type.PARTICULES));
        options.add(new PickerMenu.Option<>(commandIcon(), Type.COMMANDE));
        new PickerMenu<>(player, "<dark_aqua><bold>" + trigger.label + " : quoi ?", options,
                type -> addAction(trigger, type), this::pickTrigger).open();
    }

    /** « Commande console », avec celles que ce serveur permet. */
    private ItemStack commandIcon() {
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.item("<gray>Marche pour tout le monde, même sans"));
        lore.add(Msg.item("<gray>la permission de la commande."));
        lore.add(Component.empty());
        List<String> allowed = plugin.actions().allowed().list();
        if (allowed.isEmpty()) {
            lore.add(Msg.item("<red>Aucune n'est permise sur ce serveur."));
        } else {
            lore.add(Msg.item("<gray>Commandes permises :"));
            for (String line : allowed.subList(0, Math.min(allowed.size(), MAX_SHOWN_COMMANDS))) {
                lore.add(Msg.item("<white>  <cmd>", Msg.ph("cmd", line)));
            }
            if (allowed.size() > MAX_SHOWN_COMMANDS) {
                lore.add(Msg.item("<dark_gray>  et " + (allowed.size() - MAX_SHOWN_COMMANDS) + " autre(s)"));
            }
            lore.add(Component.empty());
            lore.add(Msg.item("<yellow>Clic : choisir"));
        }
        return Icons.of(Material.COMMAND_BLOCK, Msg.item("<white>" + typeName(Type.COMMANDE)), lore);
    }

    private void addAction(Trigger trigger, Type type) {
        switch (type) {
            case MESSAGE -> ask(Question.colored(typeName(type) + " : " + trigger.label.toLowerCase(Locale.ROOT), "Message", null,
                            NamedTextColor.WHITE, "<white><aqua>{joueur}</aqua> = son pseudo, <aqua>{cible_nom}</aqua> = nom de la cible.")
                            .withMaxLength(ItemBehavior.MAX_VALUE_LENGTH), text -> add(trigger, type, text, ""));
            case SON -> Pickers.sound(player, key -> {
                if (key != null) {
                    adjustSound(trigger, key);
                } else {
                    ask(Question.word("Autre son", "Son, volume et hauteur", null, "<yellow>Le son, puis le volume et la hauteur si "
                            + "besoin.", "<yellow>Par exemple <white>monpack:cloche</white> ou "
                            + "<white>block.note_block.pling 1 2</white>."), text -> add(trigger, type, sound(text),
                            "son (identifiant), volume de 0,1 à 10, hauteur de 0,5 à 2"));
                }
            }, () -> pickType(trigger));
            case EFFET -> Pickers.effect(player, effectType -> adjustEffect(effectType, true,
                    spec -> add(trigger, type, effect(effectType, spec), "")), this::open);
            case PARTICULES -> pickParticle(trigger);
            case COMMANDE -> askCommand(trigger, "", null, cmd -> add(trigger, type, cmd, ""), () -> pickType(trigger));
        }
    }

    /**
     * Demande une commande dans une fenêtre (voir {@link TextDialog}), rouverte avec la raison tant qu'elle est
     * refusée. {@code apply} l'enregistre et renvoie true si c'est accepté ; {@code back} : suite après « Annuler ».
     */
    private void askCommand(Trigger trigger, String text, String problem, Predicate<String> apply, Runnable back) {
        List<String> allowed = plugin.actions().allowed().list();
        if (allowed.isEmpty()) {
            plugin.actions().explainAllowed(player);
            back.run();
            return;
        }
        TextDialog.open(plugin, player, Component.text(typeName(Type.COMMANDE) + " : " + trigger.label.toLowerCase(Locale.ROOT)),
                commandHelp(trigger, allowed, problem),
                new TextDialog.Field("Commande de la console", ItemBehavior.MAX_VALUE_LENGTH, text, "Terminé"), typed -> {
            String why = null;
            String cmd = typed == null ? null : typed.strip();
            if (cmd != null) {
                if (cmd.startsWith("/")) cmd = cmd.substring(1).strip();
                if (cmd.isEmpty()) why = "la commande est vide";
                else if (cmd.length() > ItemBehavior.MAX_VALUE_LENGTH) why = "la commande est trop longue";
                else if (!apply.test(cmd)) why = plugin.actions().allowed().problem(new Action(trigger, Type.COMMANDE, cmd));
            }
            if (!available()) {
                explainGone();
            } else if (player.hasPermission(Perms.STAFF)) {
                if (why != null) askCommand(trigger, cmd, why, apply, back);
                else if (cmd == null) back.run();
                else open();
            }
        });
    }

    /** Au-dessus du champ : la raison d'un refus, ce que ce serveur permet, et comment écrire la commande. */
    private List<Component> commandHelp(Trigger trigger, List<String> allowed, String problem) {
        List<Component> lines = new ArrayList<>();
        if (problem != null) lines.add(Msg.parse("<red>Refusé : <why>.", Msg.ph("why", problem)));
        // D'abord les simples noms, sur une ligne ; puis les commandes complètes, à recopier telles quelles.
        String names = allowed.stream().filter(line -> !line.contains(" ")).collect(Collectors.joining(", "));
        if (!names.isEmpty()) lines.add(Msg.parse("<yellow>Commandes permises : <white><names>", Msg.ph("names", names)));
        allowed.stream().filter(line -> line.contains(" "))
                .forEach(line -> lines.add(Msg.parse("<yellow>Permise telle quelle : <white><line>", Msg.ph("line", line))));
        COMMAND_EXAMPLES.stream()
                .filter(line -> plugin.actions().allowed().allows(new Action(trigger, Type.COMMANDE, line))).limit(2)
                .forEach(line -> lines.add(Msg.parse("<yellow>Exemple : <white><line>", Msg.ph("line", line))));
        lines.add(Msg.parse("<white><aqua>{joueur}</aqua> = celui qui utilise l'item. Sans lui, la console ne sait pas pour qui."));
        if (trigger == Trigger.FRAPPE || trigger == Trigger.ELIMINATION) {
            lines.add(Msg.parse("<white><aqua>{cible}</aqua> = le joueur ou la créature touchée."));
        }
        if (player.hasPermission(Perms.ADMIN)) {
            lines.add(Msg.parse("<gray>Pour en permettre une autre : config.yml, " + AllowedCommands.PATH + ", puis "
                    + plugin.msg().command() + " reload."));
        }
        return lines;
    }

    /** Ajoute l'action, ou explique ce qui est attendu si la saisie était invalide (valeur null). */
    private boolean add(Trigger trigger, Type type, String value, String expected) {
        if (value == null) return invalid(expected);
        return plugin.actions().change(target, a -> a.plus(new Action(trigger, type, value)));
    }

    /** Volume et hauteur d'un son choisi dans la liste, avec un bouton pour l'écouter avant de valider. */
    private void adjustSound(Trigger trigger, Key key) {
        // En centièmes : mêmes bornes que la saisie (volume 0,1 à 10, hauteur 0,5 à 2).
        adjust("<dark_aqua><bold>Son", List.of(
                        ValueMenu.field("Volume", Material.NOTE_BLOCK, 10, 1000, v -> Values.number(v / 100.0), 10, 100).value(100),
                        ValueMenu.field("Hauteur (1 = normale)", Material.AMETHYST_SHARD, 50, 200, v -> Values.number(v / 100.0), 5, 10, 50)
                                .value(100)),
                v -> Icons.of(Material.JUKEBOX, "<white><bold>Écouter", "<dark_gray>" + key.asString(), "",
                        "<yellow>Clic : jouer le son"),
                v -> player.playSound(Sound.sound(key, Sound.Source.PLAYER, v[0] / 100f, v[1] / 100f)),
                v -> add(trigger, Type.SON, key.asString() + " " + Values.number(v[0] / 100.0) + " "
                        + Values.number(v[1] / 100.0), ""));
    }

    /** Valeur d'une action « son » (« identifiant volume hauteur »), ou null si la saisie est invalide. */
    private String sound(String text) {
        String[] parts = text.strip().split("\\s+");
        if (parts.length > 3) return null;
        Key key = Values.key(parts[0]);
        Double volume = parts.length > 1 ? Values.decimal(parts[1], 0.1, 10) : Double.valueOf(1);
        Double pitch = parts.length > 2 ? Values.decimal(parts[2], 0.5, 2) : Double.valueOf(1);
        if (key == null || volume == null || pitch == null) return null;
        if (RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT).get(key) == null) {
            plugin.msg().send(player, "<gray>Son inconnu du serveur : il doit venir d'un pack de ressources, sinon on "
                    + "n'entendra rien.");
        }
        return key.asString() + " " + Values.number(volume) + " " + Values.number(pitch);
    }

    /** Valeur d'une action « effet » : « identifiant ticks amplificateur chance ». */
    private static String effect(PotionEffectType type, Values.EffectSpec spec) {
        return type.getKey().asString() + " " + spec.ticks() + " " + spec.amplifier() + " " + spec.chance();
    }

    private void pickParticle(Trigger trigger) {
        List<PickerMenu.Option<Particle>> options = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.PARTICLE_TYPE).stream()
                // Les particules qui demandent des données (couleur, bloc...) ne sont pas proposées.
                .filter(p -> p.getDataType() == Void.class)
                .sorted(Comparator.comparing(p -> p.getKey().asString()))
                .forEach(p -> options.add(new PickerMenu.Option<>(Icons.of(Material.FIREWORK_STAR,
                        "<white>" + Msg.escape(p.getKey().getKey()), "<dark_gray>" + p.getKey().asString(), "",
                        "<yellow>Clic : choisir"), p)));
        new PickerMenu<>(player, "<dark_aqua><bold>Choisir des particules", options,
                particle -> adjust("<dark_aqua><bold>Particules", List.of(ValueMenu.field("Nombre de particules",
                                Material.FIREWORK_STAR, 1, MAX_PARTICLES, String::valueOf, 1, 10, 50).value(20)),
                        v -> Icons.of(Material.FIREWORK_STAR, "<white><bold>Voir",
                                "<gray>" + Msg.escape(particle.getKey().getKey()) + " × " + v[0],
                                "", "<yellow>Clic : en faire apparaître autour de toi"),
                        // Comme ActionRunner, mais visible du seul joueur qui règle.
                        v -> player.spawnParticle(particle, player.getLocation().add(0, 1, 0), (int) v[0], 0.4, 0.6, 0.4, 0.02),
                        v -> add(trigger, Type.PARTICULES, particle.getKey().asString() + " " + v[0], "")),
                this::open).open();
    }
}
