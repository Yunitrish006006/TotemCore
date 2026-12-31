package dev.totem.core.client.settings;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.core.api.v1.client.observer.*;
import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import dev.totem.core.network.SettingsPayloads.Open;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class SettingsClientGameTest implements FabricClientGameTest {
    private static final String[] MOBS = ("villager cow wolf zombie slime bat sheep pig chicken rabbit fox cat "
            + "zombie_villager husk frostbite spider cave_spider bee parrot frog tadpole turtle axolotl cod "
            + "salmon tropical_fish pufferfish squid glow_squid dolphin nautilus drowned horse donkey mule camel "
            + "llama goat mooshroom panda armadillo sniffer polar_bear ocelot hoglin piglin strider magma_cube").split(" ");

    private static Open example() {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < MOBS.length; i++) {
            rows.add(new Row("minecraft:" + MOBS[i], Group.ANIMALS, i < 6 ? Lock.OPEN : Lock.ECOLOGY_DISABLED,
                    i < 3, i < 3, i < 6 ? i * 4 : 0));
        }
        return new Open(7, List.of("jepa"), new Page("jepa", Mode.ALL, rows));
    }

    private static void check(boolean ok) { if (!ok) throw new AssertionError("Settings invariant failed"); }
    private static void press(SettingsScreen s, String key) {
        Button b = s.children().stream().filter(w -> w instanceof Button button && button.active
                && button.getMessage().getString().equals(SettingsScreen.tr(key).getString()))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("Missing button " + key));
        var click = new MouseButtonEvent(b.getX() + 3, b.getY() + 3, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        s.mouseClicked(click, false);
        s.mouseReleased(click);
    }

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1280, 720);
            context.runOnClient(client -> client.setScreenAndShow(new SettingsScreen(example(), null)));
            context.waitTicks(4);
            context.takeScreenshot("settings-list");
            var stops = new AtomicInteger();
            var handle = context.computeOnClient(client -> {
                client.setLastInputType(net.minecraft.client.InputType.MOUSE);
                var local = (SettingsScreen) client.gui.screen();
                var provider = ObserverScreenProviders.discover().get("totem_core_settings");
                var initial = provider.capture(local, 1).orElseThrow();
                var h = provider.create(new ObserverScreenContext(UUID.randomUUID(), "Target", stops::incrementAndGet), initial);
                var remote = (SettingsScreen) h.screen();
                check(!remote.gallery && remote.draft.mode == Mode.ALL && remote.totem$isObserverReadOnly());
                EditBox box = local.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                        .findFirst().orElseThrow();
                box.setValue("private_query");
                var hidden = provider.capture(local, 2).orElseThrow();
                check(!new String(hidden.ownerPayload(), StandardCharsets.UTF_8).contains("private_query"));
                box.setValue("cow");
                check(local.filtered == 2);
                press(local, "on");
                check(local.draft.mode == Mode.CUSTOM && local.draft.effective() == 61);
                box.setValue("");
                press(local, "gallery");
                check(local.gallery && local.draft.effective() == 61);
                var updated = provider.capture(local, 3).orElseThrow();
                h.applySnapshot(updated);
                h.applySnapshot(initial);
                h.applySnapshot(new ObserverScreenSnapshot(provider.familyId(), "invalid", 1, 4, null,
                        List.of(), null, Map.of(), initial.ownerPayload()));
                check(remote.gallery && remote.draft.effective() == 61);
                check(provider.capture(remote, 5).isEmpty());
                return h;
            });
            context.waitTicks(5);
            context.takeScreenshot("settings-gallery");
            String language = context.computeOnClient(client -> client.options.languageCode);
            dev.totem.core.gametest.client.ManualContentsClientGameTest.reloadLanguage(context, "zh_tw");
            context.waitTicks(4);
            context.takeScreenshot("settings-gallery-zh-tw");
            for (int i = 0; i < 16; i++) {
                context.runOnClient(client -> client.gui.screen().mouseScrolled(100, 100, 0, -1));
                context.waitTicks(1);
            }
            context.runOnClient(client -> {
                var remote = (SettingsScreen) handle.screen();
                client.setScreenAndShow(remote);
                handle.applyCursor(new ObserverRemoteCursor(8, 70, 100, 320, 240, new ItemStack(Items.APPLE)));
                handle.applyCursor(new ObserverRemoteCursor(7, 0, 0, 320, 240, ItemStack.EMPTY));
                check(remote.remote.sequence() == 8 && remote.remote.carriedStack().is(Items.APPLE));
                check(remote.children().stream().noneMatch(w -> w instanceof Button b && b.active));
                remote.mouseClicked(new MouseButtonEvent(15, 10, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
                remote.mouseScrolled(15, 10, 0, -1);
                remote.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
                remote.charTyped(new CharacterEvent('a'));
                check(remote.gallery && remote.draft.effective() == 61 && remote.offset == 0 && stops.get() == 0);
            });
            context.waitTicks(5);
            context.takeScreenshot("settings-observer");
            context.runOnClient(client -> {
                var remote = (SettingsScreen) handle.screen();
                var other = new Page("alternate", Mode.NONE, example().page().rows());
                var source = new SettingsScreen(new Open(10, List.of("alternate"), other), null);
                handle.applySnapshot(new SettingsObserver().capture(source, 6).orElseThrow());
                check(remote.draft.page.equals(other) && remote.draft.mode == Mode.NONE);
                remote.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                check(stops.get() == 1);
                client.setScreenAndShow(null);
                handle.applyCursor(new ObserverRemoteCursor(9, 1, 2, 320, 240, ItemStack.EMPTY));
                check(remote.closed && remote.remote == null);

            });
            dev.totem.core.gametest.client.ManualContentsClientGameTest.reloadLanguage(context, language);
            context.waitTicks(5);
        }
    }
}
