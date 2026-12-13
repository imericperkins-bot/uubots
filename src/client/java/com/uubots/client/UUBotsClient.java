package com.uubots.client;

import com.uubots.BotEntity;
import com.uubots.UUBots;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class UUBotsClient implements ClientModInitializer {
    private static final ResourceLocation SKIN = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");

    private static class Renderer extends HumanoidMobRenderer<BotEntity, PlayerModel<BotEntity>> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        }

        @Override
        public ResourceLocation getTextureLocation(BotEntity entity) {
            // Resource pack skin: assets/uubots/textures/entity/<botname in lowercase>.png (64x64, wide arms)
            String name = entity.botName().toLowerCase(Locale.ROOT);
            if (!name.matches("[a-z0-9_]+")) return SKIN;
            ResourceLocation own = ResourceLocation.fromNamespaceAndPath("uubots", "textures/entity/" + name + ".png");
            return Minecraft.getInstance().getResourceManager().getResource(own).isPresent() ? own : SKIN;
        }
    }

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(UUBots.BOT, Renderer::new);
    }
}
