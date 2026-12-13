package com.uubots.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface PlayerInfoAccessor {
    @Mutable
    @Accessor("entries")
    void uubots$setEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
