package com.zee.terminator.entity;

import com.zee.terminator.TerminatorMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.core.Registry;

public final class ModEntityTypes {
    public static final ResourceKey<EntityType<?>> TERMINATOR_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(TerminatorMod.MOD_ID, "terminator")
    );

    public static final EntityType<TerminatorEntity> TERMINATOR = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            TERMINATOR_KEY,
            EntityType.Builder.<TerminatorEntity>of(TerminatorEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build(TERMINATOR_KEY)
    );

    private ModEntityTypes() {
    }

    public static void initialize() {
        FabricDefaultAttributeRegistry.register(TERMINATOR, Zombie.createAttributes());
    }
}
