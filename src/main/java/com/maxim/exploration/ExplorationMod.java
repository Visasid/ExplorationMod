package com.maxim.exploration;

import com.maxim.exploration.event.PortalActivationHandler;
import com.maxim.exploration.registry.ModBlocks;
import com.maxim.exploration.registry.ModCreativeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(ExplorationMod.MODID)
public class ExplorationMod {

    public static final String MODID = "exploration";

    public ExplorationMod(IEventBus modEventBus) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.ITEMS.register(modEventBus);
        modEventBus.register(ModCreativeTabs.class);

        NeoForge.EVENT_BUS.register(new PortalActivationHandler());
    }
}
