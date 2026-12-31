package dev.totem.core;

import dev.totem.core.api.v1.gamerule.TotemGameRuleCategories;
import dev.totem.core.api.v1.manual.TotemManualOnboarding;
import dev.totem.core.migration.LegacyAliasBootstrap;
import dev.totem.core.migration.LegacyAdvancementMigration;
import dev.totem.core.network.TotemManualPayloadRegistration;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared Totem API, migration compatibility and first-step manual initializer. */
public final class TotemCore implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("TotemCore");

    @Override
    public void onInitialize() {
        TotemGameRuleCategories.register();
        dev.totem.core.player.TotemPlayerDirectoryData.register();
        LegacyAliasBootstrap.register();
        LegacyAdvancementMigration.register();
        TotemManualPayloadRegistration.register();
        dev.totem.core.network.SettingsServer.register();
        TotemManualOnboarding.register();
        LOGGER.info(
                "TotemCore API {}.{} initialized with guided manual onboarding and {} legacy item aliases",
                1,
                1,
                LegacyAliasBootstrap.aliasCount()
        );
    }
}
