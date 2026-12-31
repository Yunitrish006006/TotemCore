package dev.totem.core.client.settings;

import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;

/** Stable row indices refer to the original server page, never the filtered view. */
final class SelectionDraft {
    final Page page;
    final long editable, defaults, original;
    Mode mode;
    long selected;

    SelectionDraft(Page page) {
        this.page = page;
        mode = page.mode();
        long available = 0, initial = 0;
        for (int i = 0; i < page.rows().size(); i++) {
            Row row = page.rows().get(i);
            if (row.lock() == Lock.OPEN) available |= 1L << i;
            if (row.selected()) selected |= 1L << i;
            if (row.defaultSelected()) initial |= 1L << i;
        }
        editable = available;
        defaults = initial;
        original = selected;
    }

    long effective() {
        return switch (mode) {
            case ALL -> editable;
            case NONE -> 0L;
            case CUSTOM -> selected & editable;
        };
    }

    boolean changed() { return mode != page.mode() || original != selected; }

    void change(long mask, long value) {
        mask &= editable;
        if (mask == 0) return;
        // Editing in ALL/NONE starts from what the administrator actually sees.
        selected = (selected & ~editable) | (effective() & ~mask) | (value & mask);
        mode = Mode.CUSTOM;
    }
}
