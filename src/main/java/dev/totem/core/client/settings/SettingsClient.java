package dev.totem.core.client.settings;

import dev.totem.core.network.SettingsPayloads.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

public final class SettingsClient {
    private SettingsClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Open.TYPE, (open, context) ->
                context.client().execute(() -> context.client().setScreenAndShow(new SettingsScreen(open, null))));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu() || client.player == null
                    || !client.player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)
                    || !ClientPlayNetworking.canSend(Save.TYPE)) return;
            var widgets = Screens.getWidgets(screen);
            var button = Button.builder(Component.translatable("totem.settings.title"),
                    ignored -> {
                        client.setScreenAndShow(null);
                        client.player.connection.sendCommand("totem config");
                    })
                    .bounds(width - 108, 5, 102, 20).build();
            widgets.add(button);
        });
    }
}
