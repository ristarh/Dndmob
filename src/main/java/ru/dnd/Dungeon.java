package ru.dnd;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Подземелье: вход-руина, лестница вниз, пять залов с ловушками, монстрами и боссом. */
class Dungeon {
    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), 2);
    }

    private static void box(ServerLevel level, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(level, o.offset(x, y, z), block);
    }

    static void build(ServerLevel level, BlockPos surface) {
        int floorY = Math.max(level.getMinBuildHeight() + 8, surface.getY() - 22);
        BlockPos o = new BlockPos(surface.getX(), floorY, surface.getZ());
        for (int x = -16; x <= 16; x += 8) for (int z = -16; z <= 64; z += 8) level.getChunkAt(o.offset(x, 0, z));

        for (int i = 0; i < 5; i++) {
            int z = i * 13;
            box(level, o, -5, -3, z - 5, 5, 6, z + 5, Blocks.DEEPSLATE_BRICKS);
            box(level, o, -4, 1, z - 4, 4, 5, z + 4, Blocks.AIR);
            for (int x : new int[]{-3, 3}) set(level, o.offset(x, 6, z), Blocks.SEA_LANTERN);
            for (int x : new int[]{-3, 3}) set(level, o.offset(x, 5, z), Blocks.CHAIN);
        }
        for (int i = 0; i < 4; i++) {
            int z = i * 13;
            box(level, o, -2, 0, z + 5, 2, 4, z + 8, Blocks.CRACKED_DEEPSLATE_BRICKS);
            box(level, o, -1, 1, z + 4, 1, 3, z + 9, Blocks.AIR);
        }

        // зал 2: стрелы из стен
        for (int dz : new int[]{-2, 0, 2}) for (int side : new int[]{-1, 1}) {
            BlockPos at = o.offset(side * 5, 1, 13 + dz);
            level.setBlock(at, Blocks.DISPENSER.defaultBlockState()
                    .setValue(DispenserBlock.FACING, side < 0 ? Direction.EAST : Direction.WEST), 2);
            if (level.getBlockEntity(at) instanceof DispenserBlockEntity d) d.setItem(0, new ItemStack(Items.ARROW, 64));
            set(level, at.offset(-side, 0, 0), Blocks.STONE_PRESSURE_PLATE);
        }
        spawner(level, o.offset(0, 1, 16), EntityType.ZOMBIE);

        // зал 3: узкий мост над лавой
        box(level, o, -4, -1, 23, 4, 0, 29, Blocks.LAVA);
        box(level, o, 0, 0, 22, 0, 0, 30, Blocks.CRACKED_DEEPSLATE_BRICKS);
        set(level, o.offset(-4, 1, 22), Blocks.AIR);
        box(level, o, 3, 0, 23, 4, 0, 24, Blocks.DEEPSLATE_BRICKS);
        spawner(level, o.offset(4, 1, 23), EntityType.SKELETON);

        // зал 4: паутина и пауки
        for (int x = -3; x <= 3; x += 2) for (int dz = -2; dz <= 2; dz += 2) set(level, o.offset(x, 1, 39 + dz), Blocks.COBWEB);
        set(level, o.offset(0, 0, 39), Blocks.MAGMA_BLOCK);
        spawner(level, o.offset(-4, 1, 39), EntityType.CAVE_SPIDER);
        spawner(level, o.offset(4, 1, 39), EntityType.SPIDER);

        // зал 5: босс и сокровища
        box(level, o, -2, 0, 54, 2, 0, 56, Blocks.GILDED_BLACKSTONE);
        for (int x : new int[]{-2, 2}) chest(level, o.offset(x, 1, 56));
        boss(level, o.offset(0, 1, 52));

        // лестница и руины наверху
        int top = surface.getY() - floorY;
        for (int y = 1; y <= top + 1; y++) {
            box(level, o, -1, y, -5, 1, y, -3, y > 5 ? Blocks.STONE_BRICKS : Blocks.AIR);
            set(level, o.offset(0, y, -5), Blocks.STONE_BRICKS);
            level.setBlock(o.offset(0, y, -4), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 2);
        }
        for (int x = -3; x <= 3; x++) for (int z = -7; z <= -1; z++) {
            if (x == 0 && z == -4) continue;
            set(level, o.offset(x, top, z), (x + z) % 3 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
            boolean edge = Math.abs(x) == 3 || z == -7;
            int height = edge ? 1 + Math.floorMod(x * 7 + z * 3, 4) : 0;
            for (int y = 1; y <= 5; y++) set(level, o.offset(x, top + y, z), y <= height ? Blocks.MOSSY_COBBLESTONE : Blocks.AIR);
        }
        set(level, o.offset(-3, top + 5, -7), Blocks.SOUL_LANTERN);
        set(level, o.offset(3, top + 5, -7), Blocks.SOUL_LANTERN);
    }

    private static void spawner(ServerLevel level, BlockPos pos, EntityType<?> type) {
        set(level, pos, Blocks.SPAWNER);
        if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner) spawner.setEntityId(type, level.getRandom());
    }

    private static void chest(ServerLevel level, BlockPos pos) {
        set(level, pos, Blocks.CHEST);
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
        var random = level.getRandom();
        chest.setItem(4, new ItemStack(Rpg.gold, 3 + random.nextInt(8)));
        chest.setItem(11, new ItemStack(Rpg.silver, 8 + random.nextInt(20)));
        chest.setItem(13, new ItemStack(Items.DIAMOND, 1 + random.nextInt(3)));
        chest.setItem(15, new ItemStack(Items.GOLDEN_APPLE, 2));
        chest.setItem(22, new ItemStack(Items.EXPERIENCE_BOTTLE, 6));
    }

    private static void boss(ServerLevel level, BlockPos pos) {
        boolean lich = level.getRandom().nextBoolean();
        Mob boss = lich ? EntityType.WITHER_SKELETON.create(level) : EntityType.ZOMBIE.create(level);
        if (boss == null) return;
        boss.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180, 0);
        boss.setCustomName(Component.literal(lich ? "Костяной лорд Морграт" : "Проклятый рыцарь Вальдор"));
        boss.setCustomNameVisible(true);
        boss.getAttribute(Attributes.SCALE).setBaseValue(1.7);
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
        boss.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(9);
        boss.setHealth(160);
        boss.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        boss.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        boss.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        boss.setPersistenceRequired();
        boss.addTag("dnd_boss");
        level.addFreshEntity(boss);
    }
}
