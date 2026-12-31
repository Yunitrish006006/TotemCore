package dev.totem.core.network;

import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class SettingsPayloads {
    private SettingsPayloads() {}
    public static final int MAX_PAGES = 16;

    public record Open(long session, List<String> modules, Page page) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath("totem-core", "settings_v1"));
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of((b, value) -> {
            b.writeLong(value.session);
            b.writeVarInt(value.modules.size());
            value.modules.forEach(id -> b.writeUtf(id, 24));
            writePage(b, value.page);
        }, b -> {
            long session = b.readLong();
            int count = b.readVarInt();
            if (count < 1 || count > MAX_PAGES) throw new IllegalArgumentException("Invalid module count");
            var modules = new ArrayList<String>(count);
            for (int i = 0; i < count; i++) modules.add(b.readUtf(24));
            return new Open(session, modules, readPage(b));
        });
        public Open {
            modules = List.copyOf(modules);
            if (!modules.contains(page.id()) || modules.size() > MAX_PAGES
                    || modules.stream().anyMatch(id -> !id.matches("[a-z][a-z0-9_]{0,23}")))
                throw new IllegalArgumentException("Invalid module list");
        }
        @Override public Type<Open> type() { return TYPE; }
    }

    public record Save(long session, Mode mode, long selected) implements CustomPacketPayload {
        public static final Type<Save> TYPE = new Type<>(Identifier.fromNamespaceAndPath("totem-core", "save_settings_v1"));
        public static final StreamCodec<FriendlyByteBuf, Save> CODEC = StreamCodec.of((b, value) ->
                b.writeLong(value.session).writeEnum(value.mode).writeLong(value.selected),
                b -> new Save(b.readLong(), b.readEnum(Mode.class), b.readLong()));
        @Override public Type<Save> type() { return TYPE; }
    }

    public static void writePage(FriendlyByteBuf b, Page page) {
        b.writeUtf(page.id(), 24);
        b.writeEnum(page.mode());
        b.writeVarInt(page.rows().size());
        for (Row row : page.rows()) {
            b.writeUtf(row.entity(), 64);
            b.writeEnum(row.group());
            b.writeEnum(row.lock());
            b.writeBoolean(row.selected());
            b.writeBoolean(row.defaultSelected());
            b.writeVarInt(row.managed());
        }
    }

    public static Page readPage(FriendlyByteBuf b) {
        String id = b.readUtf(24);
        Mode mode = b.readEnum(Mode.class);
        int size = b.readVarInt();
        if (size < 1 || size > 64) throw new IllegalArgumentException("Invalid row count");
        var rows = new ArrayList<Row>(size);
        for (int i = 0; i < size; i++)
            rows.add(new Row(b.readUtf(64), b.readEnum(Group.class), b.readEnum(Lock.class),
                    b.readBoolean(), b.readBoolean(), b.readVarInt()));
        return new Page(id, mode, rows);
    }
}
