package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Messages gardés pour être montrés dans une fenêtre, au lieu de partir dans le chat. */
class MsgTest {

    private final Msg msg = new Msg(() -> "<gold>[IC] ", () -> "ic");

    private static CommandSender sender(List<String> received) {
        return (CommandSender) Proxy.newProxyInstance(MsgTest.class.getClassLoader(), new Class<?>[]{CommandSender.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "sendMessage" -> {
                        received.add(ItemText.plain((Component) args[0]));
                        yield null;
                    }
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> null;
                });
    }

    @Test
    void heldMessagesAreNotSentUntilDelivered() {
        List<String> chat = new ArrayList<>();
        CommandSender player = sender(chat);
        List<Component> held = msg.hold(player, () -> msg.send(player, "<red>Refusé"));
        assertEquals(List.of(), chat);
        assertEquals(List.of("Refusé"), held.stream().map(ItemText::plain).toList()); // sans le préfixe du chat
        msg.deliver(player, held);
        msg.send(player, "Ensuite");
        assertEquals(List.of("[IC] Refusé", "[IC] Ensuite"), chat);
    }

    @Test
    void messagesToOthersAreSent() {
        List<String> chat = new ArrayList<>(), other = new ArrayList<>();
        CommandSender player = sender(chat), target = sender(other);
        assertEquals(1, msg.hold(player, () -> {
            msg.send(target, "Pour toi");
            msg.send(player, "Pour moi");
        }).size());
        assertEquals(List.of("[IC] Pour toi"), other);
        assertEquals(List.of(), chat);
    }

    /** Une erreur pendant l'action ne laisse pas le joueur privé de ses messages suivants. */
    @Test
    void anErrorStopsHolding() {
        List<String> chat = new ArrayList<>();
        CommandSender player = sender(chat);
        assertThrows(IllegalStateException.class, () -> msg.hold(player, () -> {
            throw new IllegalStateException();
        }));
        msg.send(player, "Toujours là");
        assertEquals(List.of("[IC] Toujours là"), chat);
    }
}
