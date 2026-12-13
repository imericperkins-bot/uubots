package com.uubots;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public class UUBots implements ModInitializer {
    public static EntityType<BotEntity> BOT;

    @Override
    public void onInitialize() {
        BOT = Registry.register(BuiltInRegistries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath("uubots", "bot"),
                EntityType.Builder.<BotEntity>of(BotEntity::new, MobCategory.MISC).sized(0.6f, 1.8f).build("bot"));
        FabricDefaultAttributeRegistry.register(BOT, BotEntity.createAttributes());

        ServerLifecycleEvents.SERVER_STARTED.register(BotManager::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> BotManager.stop());
        ServerTickEvents.END_SERVER_TICK.register(server -> BotManager.tick());
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                BotManager.onChat(sender, message.signedContent()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> BotManager.onJoin(handler.getPlayer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> Commands.register(dispatcher));
    }
}
