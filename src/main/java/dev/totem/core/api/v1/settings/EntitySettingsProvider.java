package dev.totem.core.api.v1.settings;

import net.minecraft.server.level.ServerPlayer;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Server-only Fabric entrypoint for a public, non-sensitive entity selection page.
 * All callbacks run on the server thread. Rows must have stable order and registry IDs.
 * Owners retain persistence and gameplay authority. No free-form text crosses this API.
 */
public interface EntitySettingsProvider {
    String ENTRYPOINT = "totem:entity_settings_v1";
    enum Mode { ALL, CUSTOM, NONE }
    enum Group { ANIMALS, MONSTERS, AQUATIC, OTHER }
    enum Lock { OPEN, ECOLOGY_DISABLED, UNAVAILABLE }

    record Row(String entity, Group group, Lock lock, boolean selected, boolean defaultSelected, int managed) {
        public Row {
            if (entity.length() > 64 || !entity.matches("[a-z0-9_.-]+:[a-z0-9_/.-]+") || managed < 0)
                throw new IllegalArgumentException("Invalid entity setting");
            Objects.requireNonNull(group);
            Objects.requireNonNull(lock);
        }
    }

    record Page(String id, Mode mode, List<Row> rows) {
        public Page {
            Objects.requireNonNull(mode);
            rows = List.copyOf(rows);
            if (!id.matches("[a-z][a-z0-9_]{0,23}") || rows.isEmpty() || rows.size() > 64
                    || rows.stream().map(Row::entity).distinct().count() != rows.size())
                throw new IllegalArgumentException("Invalid settings page");
        }
    }

    /** Lowercase command root. Core also installs /<id> config. */
    String id();
    Page read(ServerPlayer player);
    /** Persist atomically before applying. Return false if saving failed. */
    boolean apply(ServerPlayer player, Mode mode, Set<String> selected);
}
