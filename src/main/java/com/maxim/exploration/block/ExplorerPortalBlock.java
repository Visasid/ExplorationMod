package com.maxim.exploration.block;

import com.maxim.exploration.ExplorationMod;
import com.maxim.exploration.portal.ExplorerTeleporter;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import static com.maxim.exploration.registry.ModDimensions.EXPLORATION_LEVEL_KEY;

import java.util.Locale;

public class ExplorerPortalBlock extends Block {

    public static final MapCodec<ExplorerPortalBlock> CODEC = simpleCodec(p -> new ExplorerPortalBlock());

    public enum Axis implements net.minecraft.util.StringRepresentable {
        X, Z;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Axis> AXIS = EnumProperty.create("axis", Axis.class);

    private static final VoxelShape X_SHAPE = Block.box(0.0, 0.0, 6.0, 16.0, 16.0, 10.0);
    private static final VoxelShape Z_SHAPE = Block.box(6.0, 0.0, 0.0, 10.0, 16.0, 16.0);

    public ExplorerPortalBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .noCollission()
                .randomTicks()
                .strength(-1.0F)
                .sound(SoundType.GLASS)
                .lightLevel(state -> 11)
                .pushReaction(PushReaction.BLOCK)
                .noLootTable());
        this.registerDefaultState(this.stateDefinition.any().setValue(AXIS, Axis.X));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Axis.X ? X_SHAPE : Z_SHAPE;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide) {
            return;
        }
		
		MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
		
		ServerLevel targetLevel = server.getLevel(EXPLORATION_LEVEL_KEY);
        if (targetLevel == null) {
            return;
        }
		
		if (entity.canChangeDimensions(level, targetLevel)) {
            ExplorerTeleporter.onEntityTouchPortal(level, pos, entity);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(100) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    net.minecraft.sounds.SoundEvents.PORTAL_AMBIENT, net.minecraft.sounds.SoundSource.BLOCKS,
                    0.5F, random.nextFloat() * 0.4F + 0.8F, false);
        }
        for (int i = 0; i < 4; ++i) {
            double dx = pos.getX() + random.nextDouble();
            double dy = pos.getY() + random.nextDouble();
            double dz = pos.getZ() + random.nextDouble();
            level.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL, dx, dy, dz, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Axis axis = state.getValue(AXIS);
        Direction side = axis == Axis.X ? Direction.EAST : Direction.NORTH;
        Block frame = com.maxim.exploration.registry.ModBlocks.EXPLORER_FRAME.get();
        return level.getBlockState(pos.relative(side)).is(frame)
                || level.getBlockState(pos.relative(side.getOpposite())).is(frame);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            // К моменту вызова onRemove блок в pos уже сменился на newState, поэтому
            // тушим начиная с соседних клеток, а не с самого pos.
            com.maxim.exploration.portal.PortalExtinguisher.extinguishNeighboring(level, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
