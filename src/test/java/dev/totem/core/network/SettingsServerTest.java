package dev.totem.core.network;

import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SettingsServerTest {
    private Page page(Mode mode, Lock lock, boolean on, int count) {
        return new Page("owner", mode, List.of(
                new Row("minecraft:cow", Group.ANIMALS, Lock.OPEN, on, true, count),
                new Row("minecraft:pig", Group.ANIMALS, lock, true, false, 0)));
    }

    @Test void rejectsStaleWritesLockedEditsAndUnknownBitsButIgnoresPopulationDrift() {
        Page p = page(Mode.CUSTOM, Lock.ECOLOGY_DISABLED, false, 3);
        assertEquals(Set.of("minecraft:cow", "minecraft:pig"),
                SettingsServer.validate(p, page(p.mode(), Lock.ECOLOGY_DISABLED, false, 7), 3).orElseThrow());
        assertTrue(SettingsServer.validate(p, p, 1).isEmpty());
        assertTrue(SettingsServer.validate(p, p, 7).isEmpty());
        assertTrue(SettingsServer.validate(p, page(Mode.ALL, Lock.ECOLOGY_DISABLED, false, 3), 3).isEmpty());
        assertTrue(SettingsServer.validate(p, page(p.mode(), Lock.OPEN, false, 3), 3).isEmpty());
        assertTrue(SettingsServer.validate(p, page(p.mode(), Lock.ECOLOGY_DISABLED, true, 3), 3).isEmpty());
    }

    @Test void onlyBoundedDistinctIdentifiersAreAccepted() {
        var row = page(Mode.ALL, Lock.OPEN, false, 0).rows().getFirst();
        assertThrows(IllegalArgumentException.class, () -> new Page("owner", Mode.NONE, List.of(row, row)));
        assertThrows(IllegalArgumentException.class, () -> new Page("owner", Mode.NONE, Collections.nCopies(65, row)));
        assertThrows(IllegalArgumentException.class, () -> new Page("bad id", Mode.ALL, List.of(row)));
        assertThrows(IllegalArgumentException.class, () -> new Row("https://example.org/secret?token=x",
                Group.OTHER, Lock.OPEN, true, false, 0));
    }
}
