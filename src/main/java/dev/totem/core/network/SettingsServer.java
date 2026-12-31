package dev.totem.core.network;

import dev.totem.core.api.v1.settings.EntitySettingsProvider;
import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import dev.totem.core.network.SettingsPayloads.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import java.util.*;

import static net.minecraft.commands.Commands.literal;

public final class SettingsServer {
    private SettingsServer() {}
    private static final Map<String, EntitySettingsProvider> PAGES = new TreeMap<>();
    private static final Map<ServerPlayer, Open> SESSIONS = new IdentityHashMap<>();
    private static long sequence;

    public static void register() {
        for (var owner : FabricLoader.getInstance().getEntrypoints(EntitySettingsProvider.ENTRYPOINT,
                EntitySettingsProvider.class)) {
            String id = owner.id();
            if (!id.matches("[a-z][a-z0-9_]{0,23}") || id.equals("totem")
                    || PAGES.size() >= SettingsPayloads.MAX_PAGES || PAGES.putIfAbsent(id, owner) != null)
                throw new IllegalStateException("Invalid or duplicate settings module " + id);
        }
        PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Save.TYPE, Save.CODEC);
        if (PAGES.isEmpty()) return;
        ServerPlayNetworking.registerGlobalReceiver(Save.TYPE, (save, context) ->
                context.server().execute(() -> save(context.player(), save)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SESSIONS.remove(handler.player));
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            java.util.function.Predicate<CommandSourceStack> admin = Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN));
            var hub = literal("config").requires(admin).executes(c -> open(c.getSource(), null));
            for (String id : PAGES.keySet()) {
                hub.then(literal(id).executes(c -> open(c.getSource(), id)));
                dispatcher.register(literal(id).then(literal("config").requires(admin)
                        .executes(c -> open(c.getSource(), id))));
            }
            dispatcher.register(literal("totem").then(hub));
        });
    }

    private static int open(CommandSourceStack source, String id) {
        if (!(source.getEntity() instanceof ServerPlayer player)
                || !player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) return 0;
        if (!ServerPlayNetworking.canSend(player, Open.TYPE)) {
            source.sendFailure(Component.translatableWithFallback("totem.settings.missing_client",
                    "Install matching TotemCore on the client and a settings provider on the server."));
            return 0;
        }
        var owner = PAGES.get(id == null ? PAGES.keySet().iterator().next() : id);
        Page page = owner.read(player);
        if (!owner.id().equals(page.id())) throw new IllegalStateException("Mismatched settings owner");
        var open = new Open(++sequence, List.copyOf(PAGES.keySet()), page);
        SESSIONS.put(player, open);
        ServerPlayNetworking.send(player, open);
        return 1;
    }

    private static void save(ServerPlayer player, Save save) {
        Open open = SESSIONS.get(player);
        if (open == null || open.session() != save.session()) return;
        SESSIONS.remove(player);
        if (!player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) return;
        var owner = PAGES.get(open.page().id());
        var selection = validate(open.page(), owner.read(player), save.selected());
        boolean success = selection.isPresent() && owner.apply(player, save.mode(), selection.get());
        player.sendSystemMessage(Component.translatable("totem.settings." + (success ? "saved" : "failed")));
    }

    // Counts change during play. Only reject changes to configuration, row identity or eligibility.
    static Optional<Set<String>> validate(Page before, Page current, long selected) {
        int size = before.rows().size();
        if (!before.id().equals(current.id()) || before.mode() != current.mode()
                || current.rows().size() != size || (size < 64 && (selected >>> size) != 0)) return Optional.empty();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < size; i++) {
            Row a = before.rows().get(i), b = current.rows().get(i);
            boolean on = (selected & (1L << i)) != 0;
            if (!a.entity().equals(b.entity()) || a.lock() != b.lock() || a.selected() != b.selected()
                    || (a.lock() != Lock.OPEN && on != a.selected())) return Optional.empty();
            if (on) ids.add(a.entity());
        }
        return Optional.of(Set.copyOf(ids));
    }
}
