package com.maxim.exploration.registry;

import com.maxim.exploration.ExplorationMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

public class ModDimensions {

    public static final ResourceKey<Level> EXPLORATION_LEVEL_KEY = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(ExplorationMod.MODID, "exploration")
    );

    public static final ResourceKey<DimensionType> EXPLORATION_TYPE_KEY = ResourceKey.create(
            Registries.DIMENSION_TYPE,
            ResourceLocation.fromNamespaceAndPath(ExplorationMod.MODID, "exploration")
    );
}
