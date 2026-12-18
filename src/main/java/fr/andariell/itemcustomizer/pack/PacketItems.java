package fr.andariell.itemcustomizer.pack;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Retouche les items au moment où ils partent vers un joueur, sans toucher à ceux du serveur : lui seul voit le changement.
 * L'API de Paper ne le permet pas, donc les paquets d'inventaire sont relus par leur nom, au démarrage. S'ils ont changé dans une
 * autre version du serveur, {@link #create} renvoie null et le reste du plugin marche comme avant.
 * <p>
 * Appelé par le thread réseau du joueur : n'utilise que le paquet, jamais le monde ni le joueur.
 */
@ChannelHandler.Sharable
final class PacketItems extends ChannelDuplexHandler {

    private static final String NAME = "itemcustomizer_items", NEXT = "packet_handler";
    private static final String GAME = "net.minecraft.network.protocol.game.";
    private static final AttributeKey<Boolean> ACTIVE = AttributeKey.valueOf("itemcustomizer:cadres");
    private static final AttributeKey<Boolean> PLAIN_NAMES = AttributeKey.valueOf("itemcustomizer:noms-tels-quels");

    /** Ce qui change en chemin. Un item : sa version modifiée, dans une copie, ou null s'il n'y a rien à changer. */
    interface Retouch {
        ItemStack toPlayer(ItemStack item, boolean plainName);

        ItemStack fromPlayer(ItemStack item);

        /** Nom écrit dans une enclume. */
        String typed(String name);
    }

    /** Un morceau de paquet (item, texte, numéro...) : le même objet s'il ne change pas. */
    private interface Change {
        Object apply(Object part) throws ReflectiveOperationException;
    }

    private final Retouch retouch;
    private final Logger log;
    private final AtomicBoolean warned = new AtomicBoolean();
    private final Map<Class<?>, Shape> toPlayer, fromPlayer;
    private final Class<?> gameItem;
    private final Method mirror, unwrap;

    /** Un paquet qui contient des items : comment le lire, et comment le refaire. */
    private record Shape(Constructor<?> make, List<Method> read) {

        static Map.Entry<Class<?>, Shape> of(String packet, Class<?>[] parts, String... readers) throws ReflectiveOperationException {
            Class<?> type = Class.forName(GAME + packet);
            List<Method> read = new ArrayList<>();
            for (String r : readers) read.add(type.getMethod(r));
            return Map.entry(type, new Shape(type.getConstructor(parts), read));
        }
    }

    private PacketItems(Retouch retouch, Logger log) throws ReflectiveOperationException {
        this.retouch = retouch;
        this.log = log;
        gameItem = Class.forName("net.minecraft.world.item.ItemStack");
        Class<?> craft = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
        mirror = craft.getMethod("asCraftMirror", gameItem);
        unwrap = craft.getMethod("unwrap", ItemStack.class);
        Class<?> i = int.class;
        toPlayer = Map.ofEntries(
                Shape.of("ClientboundContainerSetContentPacket", new Class<?>[]{i, i, List.class, gameItem},
                        "containerId", "stateId", "items", "carriedItem"),
                Shape.of("ClientboundContainerSetSlotPacket", new Class<?>[]{i, i, i, gameItem},
                        "getContainerId", "getStateId", "getSlot", "getItem"),
                Shape.of("ClientboundSetPlayerInventoryPacket", new Class<?>[]{i, gameItem}, "slot", "contents"),
                Shape.of("ClientboundSetCursorItemPacket", new Class<?>[]{gameItem}, "contents"));
        fromPlayer = Map.ofEntries(
                Shape.of("ServerboundSetCreativeModeSlotPacket", new Class<?>[]{short.class, gameItem}, "slotNum", "itemStack"),
                Shape.of("ServerboundRenameItemPacket", new Class<?>[]{String.class}, "getName"));
    }

    /** null si ce serveur n'a pas les paquets attendus. */
    static PacketItems create(Retouch retouch, Logger log) {
        try {
            return new PacketItems(retouch, log);
        } catch (ReflectiveOperationException | LinkageError e) {
            log.warning("Cadres d'infobulle indisponibles sur cette version du serveur (" + e + ") : les items gardent "
                    + "l'infobulle ordinaire.");
            return null;
        }
    }

    /** Les prochains items envoyés à ce joueur seront retouchés. */
    void start(Player player) {
        onPipeline(player, p -> {
            if (p.get(NAME) == null && p.get(NEXT) != null) p.addBefore(NEXT, NAME, this);
            p.channel().attr(ACTIVE).set(true);
        });
    }

    /**
     * {@code plain} : lui envoyer les noms tels quels. Nécessaire devant une enclume, où le jeu met le nom dans la case de saisie et le
     * renvoie : modifié, il remplacerait le vrai nom et ses couleurs.
     */
    void plainNames(Player player, boolean plain) {
        onPipeline(player, p -> p.channel().attr(PLAIN_NAMES).set(plain ? true : null));
    }

    /** Ils ne le seront plus. Ceux qu'il renvoie restent relus : il peut encore en tenir un qui a été retouché. */
    void stop(Player player) {
        onPipeline(player, p -> p.channel().attr(ACTIVE).set(null));
    }

    /** Plus rien de ce plugin sur la connexion de ce joueur. */
    void remove(Player player) {
        onPipeline(player, p -> {
            p.channel().attr(ACTIVE).set(null);
            if (p.get(NAME) != null) p.remove(NAME);
        });
    }

    /** Sur le thread réseau du joueur, donc à sa place parmi les paquets déjà en route. */
    private void onPipeline(Player player, Consumer<ChannelPipeline> change) {
        try {
            Object connection = field(player.getClass().getMethod("getHandle").invoke(player), "connection");
            Channel channel = (Channel) field(field(connection, "connection"), "channel");
            channel.eventLoop().execute(() -> change.accept(channel.pipeline()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
    }

    private static Object field(Object from, String name) throws ReflectiveOperationException {
        Field f = from.getClass().getField(name);
        return f.get(from);
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object packet, ChannelPromise promise) throws Exception {
        if (ctx.channel().attr(ACTIVE).get() != null) {
            boolean plainName = ctx.channel().attr(PLAIN_NAMES).get() != null;
            packet = rewrite(packet, toPlayer, part -> item(part, i -> retouch.toPlayer(i, plainName)));
        }
        super.write(ctx, packet, promise);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object packet) throws Exception {
        super.channelRead(ctx, rewrite(packet, fromPlayer, part -> part instanceof String name ? typed(name) : item(part, retouch::fromPlayer)));
    }

    /** Le paquet refait, ou le même s'il n'y a rien à changer ou si quelque chose cloche : le joueur reçoit toujours son inventaire. */
    private Object rewrite(Object packet, Map<Class<?>, Shape> shapes, Change change) {
        Shape shape = shapes.get(packet.getClass());
        if (shape == null) return packet;
        try {
            boolean changed = false;
            Object[] parts = new Object[shape.read().size()];
            for (int i = 0; i < parts.length; i++) {
                Object part = shape.read().get(i).invoke(packet);
                parts[i] = part instanceof List<?> items ? all(items, change) : change.apply(part);
                changed |= parts[i] != part;
            }
            return changed ? shape.make().newInstance(parts) : packet;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn(e);
            return packet;
        }
    }

    /** La même liste si aucun item ne change. */
    private static List<?> all(List<?> items, Change change) throws ReflectiveOperationException {
        List<Object> out = null;
        for (int i = 0; i < items.size(); i++) {
            Object before = items.get(i), after = change.apply(before);
            if (after == before) continue;
            if (out == null) out = new ArrayList<>(items);
            out.set(i, after);
        }
        return out == null ? items : out;
    }

    private Object item(Object part, Function<ItemStack, ItemStack> change) throws ReflectiveOperationException {
        if (!gameItem.isInstance(part)) return part;
        ItemStack changed = change.apply((ItemStack) mirror.invoke(null, part));
        return changed == null ? part : unwrap.invoke(null, changed);
    }

    private String typed(String name) {
        String clean = retouch.typed(name);
        return clean.equals(name) ? name : clean;
    }

    private void warn(Throwable e) {
        Throwable cause = e instanceof InvocationTargetException && e.getCause() != null ? e.getCause() : e;
        if (warned.compareAndSet(false, true)) {
            log.log(Level.WARNING, "Cadre d'infobulle non ajouté, l'infobulle reste ordinaire (signalé une seule fois) :", cause);
        }
    }
}
