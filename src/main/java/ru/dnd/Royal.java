package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.RegisterEvent;

import static ru.dnd.Build.set;

/** Трон, гербы, знамёна, цветы и вкладка мода в творческом инвентаре. */
class Royal {
    static Block throne, emblem, dragonEmblem, treeEmblem, banner;
    static final String[] WEAPONS = {"wall_swords", "wall_axes", "wall_spears", "wall_bow", "wall_shield"};
    static final Block[] weapons = new Block[WEAPONS.length];

    static final String[] SARCOPHAGI = {"stone", "silver", "gold", "aqua", "fortune", "war", "moon", "sun"};
    static final Block[] sarcophagi = new Block[SARCOPHAGI.length];

    /** Блок, повёрнутый лицом в одну из четырёх сторон. */
    static class Facing extends Block {
        static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        private final boolean wall;

        Facing(boolean wall) {
            super(BlockBehaviour.Properties.of().strength(1f).noOcclusion());
            this.wall = wall;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            if (!wall) return Block.box(0, 0, 0, 16, 16, 16);
            return switch (state.getValue(FACING)) {
                case SOUTH -> Block.box(0, 0, 0, 16, 16, 1);
                case EAST -> Block.box(0, 0, 0, 1, 16, 16);
                case WEST -> Block.box(15, 0, 0, 16, 16, 16);
                default -> Block.box(0, 0, 15, 16, 16, 16);
            };
        }
    }

    static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, DndMod.id("royal_throne"), () -> throne = new Facing(false));
        event.register(Registries.BLOCK, DndMod.id("emblem_asteria"), () -> emblem = new Facing(true));
        event.register(Registries.BLOCK, DndMod.id("emblem_dragon"), () -> dragonEmblem = new Facing(true));
        event.register(Registries.BLOCK, DndMod.id("emblem_tree"), () -> treeEmblem = new Facing(true));
        event.register(Registries.BLOCK, DndMod.id("royal_banner"), () -> banner = new Facing(true));
        event.register(Registries.ITEM, DndMod.id("royal_throne"), () -> new BlockItem(throne, new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("emblem_asteria"), () -> new BlockItem(emblem, new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("emblem_dragon"), () -> new BlockItem(dragonEmblem, new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("emblem_tree"), () -> new BlockItem(treeEmblem, new Item.Properties()));
        event.register(Registries.ITEM, DndMod.id("royal_banner"), () -> new BlockItem(banner, new Item.Properties()));
        for (int i = 0; i < WEAPONS.length; i++) {
            int n = i;
            event.register(Registries.BLOCK, DndMod.id(WEAPONS[n]), () -> weapons[n] = new Facing(true));
            event.register(Registries.ITEM, DndMod.id(WEAPONS[n]), () -> new BlockItem(weapons[n], new Item.Properties()));
        }
        for (int i = 0; i < SARCOPHAGI.length; i++) {
            int n = i;
            String id = "sarcophagus_" + SARCOPHAGI[n];
            event.register(Registries.BLOCK, DndMod.id(id), () -> sarcophagi[n] = new Sarcophagus(n));
            event.register(Registries.ITEM, DndMod.id(id), () -> new BlockItem(sarcophagi[n], new Item.Properties()));
        }
        event.register(Registries.CREATIVE_MODE_TAB, DndMod.id("tab"), () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.dndmod"))
                .icon(() -> Magic.book(Spell.FIRE))
                .displayItems((parameters, output) -> BuiltInRegistries.ITEM.stream()
                        .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("dndmod"))
                        .forEach(output::accept))
                .build());
    }

    static void place(ServerLevel level, BlockPos pos, Block block, Direction facing) {
        level.setBlock(pos, block.defaultBlockState().setValue(Facing.FACING, facing), 18);
    }

    /** Клумба: земля и цветок (высокие цветы из двух половин). */
    static void flower(ServerLevel level, BlockPos ground, int kind) {
        Block[] flowers = {Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.LILAC, Blocks.POPPY, Blocks.CORNFLOWER,
                Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.OXEYE_DAISY, Blocks.BLUE_ORCHID};
        Block flower = flowers[Math.floorMod(kind, flowers.length)];
        set(level, ground, Blocks.GRASS_BLOCK);
        BlockState state = flower.defaultBlockState();
        level.setBlock(ground.above(), state, 18);
        if (flower instanceof DoublePlantBlock) {
            level.setBlock(ground.above(2), state.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 18);
        }
    }
}
