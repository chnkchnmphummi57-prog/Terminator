package com.zee.terminator.client;

import com.zee.terminator.entity.ModEntityTypes;
import com.zee.terminator.entity.TerminatorEntity;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.EntityType;

public final class TerminatorClient implements ClientModInitializer {
    private static final ResourceLocation[] SKINS = {
            ResourceLocation.fromNamespaceAndPath("terminator", "textures/entity/terminator_1.png"),
            ResourceLocation.fromNamespaceAndPath("terminator", "textures/entity/terminator_2.png"),
            ResourceLocation.fromNamespaceAndPath("terminator", "textures/entity/terminator_3.png")
    };

    @Override
    public void onInitializeClient() {
        EntityRenderers.register((EntityType) ModEntityTypes.TERMINATOR, context -> new ZombieRenderer(context) {
            @Override
            public ResourceLocation getTextureLocation(Zombie entity) {
                int index = Math.floorMod(entity.getUUID().hashCode(), SKINS.length);
                return SKINS[index];
            }
        });
    }
}
