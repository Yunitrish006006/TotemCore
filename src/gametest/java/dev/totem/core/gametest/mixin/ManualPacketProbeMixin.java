package dev.totem.core.gametest.mixin;

import dev.totem.core.gametest.client.ManualPacketProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ManualPacketProbeMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void totemTest$record(Packet<?> packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) ManualPacketProbe.record();
    }
}
