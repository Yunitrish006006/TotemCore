package dev.totem.core.client.settings;

import dev.totem.core.api.v1.client.observer.*;
import dev.totem.core.api.v1.settings.EntitySettingsProvider.*;
import dev.totem.core.network.SettingsPayloads.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;

import java.util.*;

public final class SettingsScreen extends Screen implements ObserverReadOnlyScreen {
    private static final int TOP = 78;
    private static final int WHITE = 0xFFFFFFFF, MUTED = 0xFFB8B8B8, GREEN = 0xFF80F497;
    private final Open open;
    private final ObserverScreenContext observer;
    private final Map<EntityType<?>, Entity> models = new HashMap<>();
    private final List<Cell> cells = new ArrayList<>();
    private record Cell(int x, int y, int width, Row row, EntityType<?> type) {}
    SelectionDraft draft;
    boolean gallery;
    int category, offset;
    long filtered;
    ObserverRemoteCursor remote;
    boolean closed;
    private EditBox search;
    private int left, area, pageSize, matches, portraitHeight;
    private String query = "";

    SettingsScreen(Open open, ObserverScreenContext observer) {
        super(tr("title"));
        this.open = open;
        this.observer = observer;
        draft = new SelectionDraft(open.page());
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("totem.settings." + key, args);
    }

    private static EntityType<?> type(Row row) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(row.entity()));
    }

    private static Component label(Row row) {
        var type = type(row);
        return type == null ? Component.literal(row.entity()) : type.getDescription();
    }

    private Button button(int x, int y, int w, Component label, boolean enabled, Runnable action) {
        Button button = Button.builder(label, ignored -> {
            if (!closed && observer == null) action.run();
        }).bounds(x, y, w, 20).build();
        button.active = enabled && observer == null;
        return addRenderableWidget(button);
    }

    void updateView() { rebuildWidgets(); }

    private void refresh() {
        var old = getFocused();
        int index = children().indexOf(old);
        rebuildWidgets();
        if (index >= 0 && index < children().size() && children().get(index) instanceof AbstractWidget widget
                && widget.active) setFocused(widget);
    }

    private void filter() {
        filtered = 0;
        String term = query.strip().toLowerCase(Locale.ROOT);
        for (int i = 0; i < draft.page.rows().size(); i++) {
            Row row = draft.page.rows().get(i);
            if ((category == 0 || category == row.group().ordinal() + 1)
                    && (row.entity().contains(term) || label(row).getString().toLowerCase(Locale.ROOT).contains(term)))
                filtered |= 1L << i;
        }
    }

    @Override protected void init() {
        area = Math.min(460, width - 16);
        left = (width - area) / 2;
        int right = left + area;
        cells.clear();
        boolean multi = open.modules().size() > 1;
        var module = button(left, 5, 86, Component.literal(draft.page.id().toUpperCase(Locale.ROOT)
                + (multi ? " >" : "")), multi && !draft.changed(), () -> {
            int next = (open.modules().indexOf(draft.page.id()) + 1) % open.modules().size();
            minecraft.player.connection.sendCommand("totem config " + open.modules().get(next));
        });
        module.setTooltip(Tooltip.create(tr(multi ? "switch" : "module")));
        button(right - 86, 5, 86, tr(gallery ? "list" : "gallery"), true, () -> {
            gallery = !gallery;
            offset = 0;
            refresh();
        });

        int modeWidth = Math.min(163, area / 2);
        if (search == null) {
            search = new EditBox(font, 0, 0, 100, 18, tr("search"));
            search.setHint(tr("search"));
            search.setMaxLength(48);
            search.setResponder(value -> {
                query = value;
                offset = 0;
                refresh();
            });
        }
        search.setX(left + 1);
        search.setY(31);
        search.setWidth(area - modeWidth - 7);
        search.active = observer == null;
        addRenderableWidget(search);
        button(right - modeWidth, 30, modeWidth, tr("mode." + draft.mode.name().toLowerCase(Locale.ROOT)), true, () -> {
            draft.mode = Mode.values()[(draft.mode.ordinal() + 1) % Mode.values().length];
            refresh();
        }).setTooltip(Tooltip.create(tr("mode_help")));

        int groups = Group.values().length + 1;
        for (int i = 0; i < groups; i++) {
            int index = i;
            String key = i == 0 ? "all" : Group.values()[i - 1].name().toLowerCase(Locale.ROOT);
            int x = left + area * i / groups;
            button(x, 54, left + area * (i + 1) / groups - x - 2, tr(key), i != category, () -> {
                category = index;
                offset = 0;
                refresh();
            });
        }

        if (observer == null) filter();
        int columns = gallery ? Math.max(3, area / 88) : 1;
        int available = height - TOP - 59;
        int rows = Math.max(1, available / (gallery ? 80 : 24));
        int rowHeight = gallery ? Math.clamp(available / rows, 80, 120) : 24;
        portraitHeight = rowHeight - 46;
        pageSize = columns * rows;
        matches = Long.bitCount(filtered);
        offset = Math.min(offset / pageSize, Math.max(0, matches - 1) / pageSize) * pageSize;
        int index = 0;
        for (int i = 0; i < draft.page.rows().size(); i++) {
            if ((filtered & (1L << i)) == 0) continue;
            int pos = index++ - offset;
            if (pos < 0 || pos >= pageSize) continue;
            Row row = draft.page.rows().get(i);
            int x = left + pos % columns * area / columns;
            int y = TOP + pos / columns * rowHeight;
            int w = area / columns - 2;
            cells.add(new Cell(x, y, w, row, type(row)));
            boolean unlocked = row.lock() == Lock.OPEN;
            long bit = 1L << i;
            boolean on = (draft.effective() & bit) != 0;
            Component state = tr(!unlocked ? "locked" : on ? "on" : "off").copy()
                    .withColor(!unlocked ? MUTED : on ? GREEN : 0xFFFF9999);
            int bw = gallery ? w - 6 : 72;
            var toggle = button(x + w - bw - 3, y + (gallery ? portraitHeight + 23 : 1), bw, state, unlocked, () -> {
                draft.change(bit, on ? 0 : bit);
                refresh();
            });
            Component info = label(row).copy().append("\n").append(tr("count", row.managed()))
                    .append("\n").append(unlocked ? tr("toggle") : tr(row.lock().name().toLowerCase(Locale.ROOT)));
            toggle.setTooltip(Tooltip.create(info));
        }

        int y = height - 54;
        button(left, y, 22, Component.literal("<"), offset > 0, () -> { offset -= pageSize; refresh(); });
        button(left + 68, y, 22, Component.literal(">"), offset + pageSize < matches,
                () -> { offset += pageSize; refresh(); });
        int batch = (area - 95) / 3;
        for (int i = 0; i < 3; i++) {
            long value = i == 0 ? -1L : i == 1 ? 0 : draft.defaults;
            button(left + 95 + batch * i, y, batch - 2, tr(i == 0 ? "enable" : i == 1 ? "disable" : "reset"),
                    (draft.editable & filtered) != 0, () -> {
                        draft.change(filtered, value);
                        refresh();
                    }).setTooltip(Tooltip.create(tr("filtered")));
        }
        button(right - 172, height - 27, 72, tr("cancel"), true, this::onClose);
        button(right - 96, height - 27, 96, tr("apply"), draft.changed(), () -> {
            ClientPlayNetworking.send(new Save(open.session(), draft.mode, draft.selected));
            onClose();
        });
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, title, width / 2, 11, WHITE);
        g.centeredText(font, (offset / pageSize + 1) + "/" + Math.max(1, (matches + pageSize - 1) / pageSize),
                left + 45, height - 48, WHITE);
        g.text(font, tr("selected", Long.bitCount(draft.effective()), draft.page.rows().size()),
                left, height - 21, draft.changed() ? 0xFFFFDD77 : GREEN);
        if (cells.isEmpty()) g.centeredText(font, tr("empty"), width / 2, TOP + 18, MUTED);
        for (var cell : cells) renderCell(g, cell);
        if (remote != null) {
            int x = (int) remote.screenX(0, width), y = (int) remote.screenY(0, height);
            g.fill(x - 4, y, x + 5, y + 1, WHITE);
            g.fill(x, y - 4, x + 1, y + 5, WHITE);
            if (!remote.carriedStack().isEmpty()) g.item(remote.carriedStack(), x + 3, y + 3);
        }
    }

    private void renderCell(GuiGraphicsExtractor g, Cell c) {
        int x = c.x, y = c.y, w = c.width;
        var row = c.row;
        int color = row.lock() == Lock.OPEN ? WHITE : MUTED;
        g.fill(x, y, x + (gallery ? w : w - 78), y + (gallery ? portraitHeight + 22 : 22), 0x59000000);
        if (observer == null && row.lock() != Lock.OPEN && g.mouseX() >= x && g.mouseX() < x + w
                && g.mouseY() >= y && g.mouseY() < y + (gallery ? portraitHeight + 43 : 22)) {
            Component help = label(row).copy().append("\n").append(tr(row.lock().name().toLowerCase(Locale.ROOT)));
            g.setTooltipForNextFrame(font.split(help, Math.min(200, width - 30)), g.mouseX(), g.mouseY());
        }
        if (gallery) {
            int mid = x + w / 2;
            if (c.type != null && minecraft.level != null) {
                Entity model = models.computeIfAbsent(c.type, t -> {
                    // Inventory portraits need an ID for item model seeds. Never add previews to the world.
                    Entity preview = t.create(minecraft.level, EntitySpawnReason.COMMAND);
                    if (preview != null) preview.setId(-1000 - models.size());
                    return preview;
                });
                if (model != null) {
                    float extent = Math.max(0.65f, Math.max(model.getBbHeight(), model.getBbWidth()));
                    float scale = Math.min(50, (portraitHeight - 6) * 0.78f / extent);
                    EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g, x, y, x + w, y + portraitHeight, scale, 0, model);
                }
            }
            g.centeredText(font, font.plainSubstrByWidth(label(row).getString(), w - 4), mid, y + portraitHeight + 1, color);
            g.centeredText(font, tr("count", row.managed()), mid, y + portraitHeight + 12, MUTED);
        } else {
            if (c.type != null) SpawnEggItem.byId(c.type).ifPresent(item -> g.item(new ItemStack(item), x + 4, y + 3));
            g.text(font, font.plainSubstrByWidth(label(row).getString(), w - 203), x + 25, y + 7, color);
            g.text(font, tr("count", row.managed()), x + w - 172, y + 7, MUTED);
        }
    }

    @Override public boolean totem$isObserverReadOnly() { return observer != null; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { closed = true; models.clear(); remote = null; }
    @Override public void onClose() {
        if (closed) return;
        if (observer != null) observer.stopObserving().run();
        else super.onClose();
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (observer == null && dy != 0 && ((dy > 0 && offset > 0) || (dy < 0 && offset + pageSize < matches))) {
            offset += dy > 0 ? -pageSize : pageSize;
            refresh();
        }
        return true;
    }
    @Override public boolean keyPressed(KeyEvent key) {
        if (observer == null) return super.keyPressed(key);
        if (key.isEscape()) onClose();
        return true;
    }
    @Override public boolean keyReleased(KeyEvent e) { return observer != null || super.keyReleased(e); }
    @Override public boolean charTyped(CharacterEvent e) { return observer != null || super.charTyped(e); }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) { return observer != null || super.mouseClicked(e, twice); }
    @Override public boolean mouseDragged(MouseButtonEvent e, double x, double y) { return observer != null || super.mouseDragged(e, x, y); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { return observer != null || super.mouseReleased(e); }
}
