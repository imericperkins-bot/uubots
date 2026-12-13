package com.uubots;

import com.mojang.authlib.GameProfile;
import com.uubots.mixin.PlayerInfoAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Lists loaded bots in the Tab menu. They are display entries only, not real connections. */
final class TabList {
    private static final Set<UUID> shown = new HashSet<>();

    static void reset() { shown.clear(); }

    static void sync(MinecraftServer server) {
        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = new ArrayList<>();
        Set<UUID> now = new HashSet<>();
        for (BotEntity bot : BotManager.bots()) {
            String name = bot.botName();
            UUID id = UUID.nameUUIDFromBytes(("uubots:" + name).getBytes(StandardCharsets.UTF_8));
            if (!now.add(id)) continue;
            int ping = 20 + Math.floorMod(name.hashCode(), 90);
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(id, new GameProfile(id, name), true, ping,
                    GameType.SURVIVAL, Component.literal(BotManager.MEMORY.get("prefix|" + name, "") + name), null));
        }
        List<UUID> gone = new ArrayList<>(shown);
        gone.removeAll(now);
        if (!gone.isEmpty()) server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(gone));
        shown.clear();
        shown.addAll(now);
        if (entries.isEmpty()) return;
        var packet = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(Action.ADD_PLAYER, Action.UPDATE_LISTED,
                Action.UPDATE_LATENCY, Action.UPDATE_GAME_MODE, Action.UPDATE_DISPLAY_NAME), List.<ServerPlayer>of());
        ((PlayerInfoAccessor) packet).uubots$setEntries(entries);
        server.getPlayerList().broadcastAll(packet);
    }
}
