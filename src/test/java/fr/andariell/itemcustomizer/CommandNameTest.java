package fr.andariell.itemcustomizer;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandNameTest {

    private static String pick(String... ours) {
        return CommandName.pick(Set.of(ours)::contains);
    }

    @Test
    void shortestNameThatIsStillOurs() {
        assertEquals("icustom", pick("ic", "icustom", "itemcustomizer"), "/ic jamais proposé : CMI l'attrape");
        assertEquals("itemcustomizer", pick("itemcustomizer"));
        assertEquals("itemcustomizer:itemcustomizer", pick());
    }
}
