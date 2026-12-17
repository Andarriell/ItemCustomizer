package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.action.ItemBehavior.Passive;
import fr.andariell.itemcustomizer.action.ItemBehavior.Protection;
import fr.andariell.itemcustomizer.action.ItemBehavior.Slot;
import fr.andariell.itemcustomizer.action.ItemBehavior.Trigger;
import fr.andariell.itemcustomizer.action.ItemBehavior.Type;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Comportement étendu (0.4) : déclencheurs, protections, effets passifs, et compatibilité avec les items existants. */
class ItemBehaviorTest {

    private static ItemBehavior full() {
        return ItemBehavior.empty()
                .plus(new Action(Type.MESSAGE, "clic"))
                .plus(new Action(Trigger.FRAPPE, Type.EFFET, "minecraft:slowness 40 0 1.0"))
                .plus(new Action(Trigger.ELIMINATION, Type.COMMANDE, "give {joueur} emerald 1"))
                .withProtections(Set.of(Protection.INGREDIENT, Protection.LIE))
                .withPassives(List.of(new Passive(Slot.PIEDS, "minecraft:speed", 1),
                        new Passive(Slot.INVENTAIRE, "minecraft:night_vision", 0)));
    }

    @Test
    void allerRetourComplet() {
        ItemBehavior b = full();
        assertEquals(b, ItemBehavior.decode(b.encode()));
        assertFalse(b.isDefault());
        assertEquals(1, b.actions(Trigger.FRAPPE).size());
    }

    /** Un item signé par la 0.2 / 0.3 garde le même texte : sa signature reste valide et il se relit à l'identique. */
    @Test
    void itemsExistantsToujoursLisibles() {
        String v03 = "itemcustomizer-actions v1\nid=0123abcd\nrecharge=2.5\nutilisations=3\nbloquer=false\n"
                + "action=message <gold>Salut {joueur} !\naction=commande give {joueur} diamond 3\n";
        ItemBehavior b = ItemBehavior.decode(v03);
        assertNotNull(b);
        assertEquals(2, b.actions(Trigger.CLIC_DROIT).size());
        assertTrue(b.protections().isEmpty());
        assertEquals(v03, b.encode(), "le texte d'un item 0.3 doit rester identique, octet pour octet");
    }

    @Test
    void lieImpliqueGardeEtNonPose() {
        ItemBehavior b = ItemBehavior.empty().withProtections(Set.of(Protection.LIE));
        assertTrue(b.protects(Protection.GARDER));
        assertTrue(b.protects(Protection.POSER));
        assertFalse(b.protects(Protection.INGREDIENT));
    }

    @Test
    void lectureTolerante() {
        ItemBehavior b = ItemBehavior.decode("itemcustomizer-actions v1\nid=ab\nprotections=ingredient,inconnue,meule\n"
                + "passif=pieds minecraft:speed 9999\npassif=nulle-part minecraft:speed 1\npassif=main\n"
                + "action.inconnu=message x\naction.frappe=message ok\n");
        assertNotNull(b);
        assertEquals(Set.of(Protection.INGREDIENT, Protection.MEULE), b.protections());
        assertEquals(1, b.passives().size());
        assertEquals(254, b.passives().getFirst().amplifier(), "niveau borné");
        assertEquals(List.of(new Action(Trigger.FRAPPE, Type.MESSAGE, "ok")), b.actions());
    }

    /** Un item qui lance des commandes, quel que soit le déclencheur, ne se distribue pas comme les autres. */
    @Test
    void itemACommandes() {
        ItemBehavior none = ItemBehavior.empty().plus(new Action(Type.MESSAGE, "x"));
        assertFalse(none.hasCommands());
        assertTrue(none.plus(new Action(Trigger.FRAPPE, Type.COMMANDE, "give {joueur} diamond 1")).hasCommands());
        assertTrue(none.plus(new Action(Trigger.CONSOMMATION, Type.COMMANDE_JOUEUR, "spawn")).hasCommands());
    }

    /** Type retiré en 0.26.0, mais présent dans des items signés avant : il doit rester lu, pour être signalé. */
    @Test
    void ancienneCommandeDuJoueurToujoursLue() {
        ItemBehavior b = ItemBehavior.decode("itemcustomizer-actions v1\nid=ab\naction=commande-joueur spawn\n");
        assertNotNull(b);
        assertEquals(List.of(new Action(Type.COMMANDE_JOUEUR, "spawn")), b.actions());
    }
}
