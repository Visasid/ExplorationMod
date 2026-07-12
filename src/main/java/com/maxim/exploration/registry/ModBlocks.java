package com.maxim.exploration.registry;

import com.maxim.exploration.ExplorationMod;
import com.maxim.exploration.block.ExplorerFrameBlock;
import com.maxim.exploration.block.ExplorerPortalBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import static com.maxim.exploration.ExplorationMod.MODID;

public class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(ExplorationMod.MODID);

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public static final DeferredBlock<ExplorerFrameBlock> EXPLORER_FRAME =
            BLOCKS.register("explorer_frame_block", ExplorerFrameBlock::new);

    public static final DeferredBlock<ExplorerPortalBlock> EXPLORER_PORTAL =
            BLOCKS.register("explorer_portal", ExplorerPortalBlock::new);

    public static final DeferredItem<BlockItem> EXPLORER_FRAME_ITEM =
            ITEMS.register("explorer_frame_block",
                    () -> new BlockItem(EXPLORER_FRAME.get(), new Item.Properties()));
}
