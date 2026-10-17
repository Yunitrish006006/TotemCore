package dev.totem.core.gametest.mixin;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read the native page state and production layout rather than duplicating its geometry. */
@Mixin(value = BookViewScreen.class, priority = 900)
public interface ManualBookTestAccess {
    @Accessor("currentPage") int totemTest$currentPage();
    @Invoker(value = "totem$spreadLeft", remap = false) int totemTest$spreadLeft();
    @Invoker(value = "totem$pageTop", remap = false) int totemTest$pageTop();
    @Invoker(value = "totem$pageStride", remap = false) int totemTest$pageStride();
}
