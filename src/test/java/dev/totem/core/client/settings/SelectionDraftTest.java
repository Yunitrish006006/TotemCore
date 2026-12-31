package dev.totem.core.client.settings;

import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SelectionDraftTest {
    @Test void selectionUsesVisibleStateAndKeepsLockedAndFilteredOutRows() {
        var page = new Page("example", Mode.ALL, List.of(
                new Row("minecraft:cow", Group.ANIMALS, Lock.OPEN, true, true, 5),
                new Row("minecraft:bat", Group.OTHER, Lock.OPEN, false, false, 0),
                new Row("minecraft:pig", Group.ANIMALS, Lock.ECOLOGY_DISABLED, true, false, 0)));
        var draft = new SelectionDraft(page);
        assertFalse(draft.changed());
        assertEquals(3, draft.effective());
        draft.change(5, 0);
        assertEquals(Mode.CUSTOM, draft.mode);
        assertEquals(6, draft.selected);
        assertEquals(2, draft.effective());
        assertTrue(draft.changed());
        draft.change(-1, draft.defaults);
        assertEquals(5, draft.selected);
        draft.mode = Mode.NONE;
        draft.change(2, 2);
        assertEquals(6, draft.selected);
        assertEquals(5, new SelectionDraft(page).selected);
    }
}
