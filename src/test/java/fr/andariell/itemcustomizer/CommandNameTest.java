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
        assertEquals("ic", pick("ic", "icustom", "itemcustomizer"));
        assertEquals("icustom", pick("icustom", "itemcustomizer"), "/ic pris par CMI");
        assertEquals("itemcustomizer", pick("itemcustomizer"));
        assertEquals("itemcustomizer:itemcustomizer", pick());
    }
}
