package dev.totem.core.client.settings;

import dev.totem.core.api.v1.client.observer.*;
import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import dev.totem.core.network.SettingsPayloads;
import io.netty.buffer.Unpooled;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.FriendlyByteBuf;

import java.util.*;

/** Only typed public settings and a result mask travel to spectators. Never the query or session. */
public final class SettingsObserver implements ObserverScreenProvider {
    @Override public String familyId() { return "totem_core_settings"; }
    @Override public int protocolVersion() { return 1; }
    @Override public Set<String> variants() { return Set.of("entities"); }

    @Override public Optional<ObserverScreenSnapshot> capture(Screen screen, long sequence) {
        if (!(screen instanceof SettingsScreen s) || s.closed || s.totem$isObserverReadOnly()) return Optional.empty();
        var out = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SettingsPayloads.writePage(out, s.draft.page);
            out.writeEnum(s.draft.mode);
            out.writeLong(s.draft.selected);
            out.writeBoolean(s.gallery);
            out.writeVarInt(s.category);
            out.writeVarInt(s.offset);
            out.writeLong(s.filtered);
            byte[] bytes = new byte[out.readableBytes()];
            out.readBytes(bytes);
            return Optional.of(new ObserverScreenSnapshot(familyId(), "entities", protocolVersion(), sequence,
                    s.getTitle(), List.of(), new int[0], Map.of(), bytes));
        } finally { out.release(); }
    }

    private record State(Page page, Mode mode, long selected, boolean gallery, int group, int offset, long filtered) {
        void show(SettingsScreen screen) {
            if (!screen.draft.page.equals(page)) screen.draft = new SelectionDraft(page);
            screen.draft.mode = mode;
            screen.draft.selected = selected;
            screen.gallery = gallery;
            screen.category = group;
            screen.offset = offset;
            screen.filtered = filtered;
            if (screen.width > 0) screen.updateView();
        }
    }

    private State decode(ObserverScreenSnapshot snapshot) {
        if (!supports(snapshot)) throw new IllegalArgumentException("Wrong settings protocol");
        var in = new FriendlyByteBuf(Unpooled.wrappedBuffer(snapshot.ownerPayload()));
        try {
            var state = new State(SettingsPayloads.readPage(in), in.readEnum(Mode.class), in.readLong(),
                    in.readBoolean(), in.readVarInt(), in.readVarInt(), in.readLong());
            int size = state.page.rows().size();
            if (in.isReadable() || state.offset < 0 || state.offset >= size || state.group < 0
                    || state.group > Group.values().length
                    || (size < 64 && ((state.selected | state.filtered) >>> size) != 0))
                throw new IllegalArgumentException("Invalid settings snapshot");
            return state;
        } finally { in.release(); }
    }

    @Override public ObserverScreenHandle create(ObserverScreenContext context, ObserverScreenSnapshot initial) {
        var state = decode(initial);
        var open = new SettingsPayloads.Open(0, List.of(state.page.id()), state.page);
        var view = new SettingsScreen(open, Objects.requireNonNull(context));
        state.show(view);
        return new ObserverScreenHandle() {
            private long sequence = initial.sequence(), cursorSequence = -1;
            @Override public Screen screen() { return view; }
            @Override public void applySnapshot(ObserverScreenSnapshot next) {
                if (view.closed || !supports(next) || next.sequence() <= sequence) return;
                State update = decode(next);
                sequence = next.sequence();
                update.show(view);
            }
            @Override public void applyCursor(ObserverRemoteCursor cursor) {
                if (view.closed || cursor.sequence() <= cursorSequence) return;
                cursorSequence = cursor.sequence();
                view.remote = cursor;
            }
        };
    }
}
