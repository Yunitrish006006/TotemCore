package dev.totem.core.gametest.client;

import dev.totem.core.gametest.mixin.ManualBookTestAccess;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.core.api.v1.client.observer.ObserverReadOnlyScreen;
import dev.totem.core.api.v1.manual.TotemManualAssembler;
import dev.totem.core.api.v1.manual.TotemManualRegistry;
import dev.totem.core.api.v1.manual.TotemManualSection;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.List;

public final class ManualContentsClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1280, 720);
            var sections = context.computeOnClient(client -> {
                var result = new ArrayList<TotemManualSection>();
                for (int i = 0; i < 36; i++) {
                    var section = new TotemManualSection(Identifier.fromNamespaceAndPath("totem-test", "chapter_" + i),
                            i, i % 2 == 0 ? "Chapter " + (i + 1) : "測試章節 " + (i + 1),
                            List.of("Test chapter body A", "Test chapter body B"));
                    TotemManualRegistry.global().register(section); result.add(section);
                }
                return List.copyOf(result);
            });
            context.runOnClient(client -> {
                var manual = TotemManualAssembler.create(sections);
                var access = BookViewScreen.BookAccess.fromItem(manual);
                require(access.getPageCount() == 2 && TotemManualAssembler.virtualPages(sections).size() > 100,
                        "Fixture must navigate virtual pages beyond physical book limits");
                client.setScreenAndShow(new BookViewScreen(access));
            });
            for (int index : new int[]{0, 4, 10, 20, 35}) {
                int tocPage = 1 + index / TotemManualAssembler.CONTENTS_ENTRIES_PER_PAGE;
                context.runOnClient(client -> ((BookViewScreen) client.gui.screen()).setPage(tocPage));
                context.waitTicks(2);
                int[] point = context.computeOnClient(client -> {
                    var book = (ManualBookTestAccess) client.gui.screen();
                    int x = book.totemTest$spreadLeft() + ((tocPage & 1) == 0 ? 0 : book.totemTest$pageStride()) + 46;
                    int y = book.totemTest$pageTop() + 50
                            + (index % TotemManualAssembler.CONTENTS_ENTRIES_PER_PAGE) * (client.font.lineHeight + 2) + 3;
                    return windowPoint(client, x, y);
                });
                context.getInput().setCursorPos(point[0], point[1]); context.waitTicks(2);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(2);
                context.runOnClient(client -> require(((ManualBookTestAccess) client.gui.screen()).totemTest$currentPage()
                        == (tocPage & ~1), "Right click unexpectedly navigated contents"));
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); context.waitTicks(5);
                int expected = TotemManualAssembler.sectionStartPage(sections, index) & ~1;
                context.runOnClient(client -> require(((ManualBookTestAccess) client.gui.screen()).totemTest$currentPage() == expected,
                        "Left-click contents entry " + index + " did not reach chapter spread " + expected));
                context.takeScreenshot("manual-contents-jump-chapter-" + index);
            }
            String language = context.computeOnClient(client -> client.options.languageCode);
            reloadLanguage(context, "zh_tw");
            context.runOnClient(client -> {
                client.setScreenAndShow(new BookViewScreen(BookViewScreen.BookAccess.fromItem(TotemManualAssembler.create(sections))));
                ((BookViewScreen) client.gui.screen()).setPage(4);
            });
            int[] translated = context.computeOnClient(client -> {
                var book = (ManualBookTestAccess) client.gui.screen();
                return windowPoint(client, book.totemTest$spreadLeft() + 46,
                        book.totemTest$pageTop() + 50 + 5 * (client.font.lineHeight + 2) + 3);
            });
            context.getInput().setCursorPos(translated[0], translated[1]); context.waitTicks(2);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); context.waitTicks(5);
            context.runOnClient(client -> require(((ManualBookTestAccess) client.gui.screen()).totemTest$currentPage()
                    == (TotemManualAssembler.sectionStartPage(sections, 35) & ~1), "Traditional Chinese contents jump failed"));
            context.takeScreenshot("manual-contents-jump-zh-tw");
            reloadLanguage(context, language);
            context.runOnClient(client -> {
                var book = new ReadOnlyManual(BookViewScreen.BookAccess.fromItem(TotemManualAssembler.create(sections)));
                client.setScreenAndShow(book);
                var access = (ManualBookTestAccess) (Object) book;
                ManualPacketProbe.reset();
                book.mouseClicked(new MouseButtonEvent(access.totemTest$spreadLeft() + access.totemTest$pageStride() + 46,
                        access.totemTest$pageTop() + 53, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
                require(access.totemTest$currentPage() == 0, "Readonly manual accepted local contents navigation");
                require(ManualPacketProbe.sent() == 0, "Readonly contents click sent a packet");
                book.setPage(50);
                require(access.totemTest$currentPage() == 50, "Readonly manual rejected remote page update");
            });
            context.takeScreenshot("manual-readonly-page-update");
            context.runOnClient(client -> {
                client.setScreenAndShow(new BookViewScreen(new BookViewScreen.BookAccess(List.of(
                        Component.literal("Jump").withStyle(s -> s.withClickEvent(new ClickEvent.ChangePage(3))),
                        Component.literal("Second"), Component.literal("Third")))));
            });
            int[] vanilla = context.computeOnClient(client -> windowPoint(client,
                    (client.gui.screen().width - 192) / 2 + 38, 34));
            context.getInput().setCursorPos(vanilla[0], vanilla[1]); context.waitTicks(2);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); context.waitTicks(5);
            context.runOnClient(client -> require(((ManualBookTestAccess) client.gui.screen()).totemTest$currentPage() == 2,
                    "Ordinary written-book ChangePage link regressed"));
            context.takeScreenshot("manual-vanilla-book-link");
            context.runOnClient(client -> client.setScreenAndShow(null));
            // Let the integrated server resume before Fabric closes the world.
            context.waitTicks(5);
        }
    }
    private static void reloadLanguage(ClientGameTestContext context, String language) {
        var reload = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CompletableFuture<Void>>();
        context.runOnClient(client -> {
            client.options.languageCode = language; client.getLanguageManager().setSelected(language);
            reload.set(client.reloadResourcePacks());
        });
        context.waitFor(client -> reload.get() != null && reload.get().isDone() && client.gui.overlay() == null);
    }
    private static int[] windowPoint(net.minecraft.client.Minecraft client, int x, int y) {
        return new int[]{(int)Math.round((double)x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth()),
                (int)Math.round((double)y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight())};
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static final class ReadOnlyManual extends BookViewScreen implements ObserverReadOnlyScreen {
        private ReadOnlyManual(BookAccess access) { super(access); }
        @Override public boolean totem$isObserverReadOnly() { return true; }
    }
}
