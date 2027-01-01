package ru.dnd;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Саркофаг: 0-2 обычные (чем богаче, тем опаснее), 3-7 с богиней. */
class Sarcophagus extends Royal.Facing {
    private final int kind;

    Sarcophagus(int kind) {
        super(false);
        this.kind = kind;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (kind >= 3 && !level.getEntitiesOfClass(Beast.class, new AABB(pos).inflate(24, 8, 24),
                b -> b.isAlive() && b.getTags().contains("dnd_crypt_boss")).isEmpty()) {
            p.displayClientMessage(Component.literal("Саркофаг запечатан. Сначала победи стража!").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        level.setBlock(pos, Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState(), 3);
        level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.6f, 1.4f);
        var random = level.random;
        give(p, Rpg.silver, 10 + random.nextInt(20));
        if (kind == 0) {
            give(p, Items.IRON_INGOT, 4 + random.nextInt(6));
            give(p, Items.BREAD, 5);
        }
        if (kind >= 1) {
            give(p, Rpg.gold, kind >= 3 ? 40 : 5 + random.nextInt(8));
            give(p, Items.DIAMOND, kind >= 3 ? 12 : 1 + random.nextInt(3));
            p.getInventory().placeItemBackInInventory(Magic.book(Spell.values()[random.nextInt(Spell.values().length)]));
        }
        if (kind == 1) give(p, item("steel_sword"), 1);
        if (kind >= 2) give(p, item(Blades.Style.values()[kind >= 3 ? (kind - 3) % 4 : random.nextInt(4)].item), 1);
        if (kind == 2) {
            give(p, item("mithril_sword"), 1);
            give(p, Items.ENCHANTED_GOLDEN_APPLE, 1);
        }
        if (kind >= 3) {
            give(p, item(kind == 7 ? "dragon_blade" : "obsidian_sword"), 1);
            give(p, Items.NETHERITE_INGOT, kind == 7 ? 4 : 2);
            give(p, Items.TOTEM_OF_UNDYING, 1);
            Goddess.values()[kind - 3].summon(p, pos.offset(0, 0, 2));
        } else if (random.nextInt(3) < kind + 1) {       // проклятие гробницы
            for (int i = 0; i <= kind; i++) {
                Mob guard = (kind == 2 ? EntityType.WITHER_SKELETON : EntityType.SKELETON).spawn(level, pos.offset(i - 1, 0, 2),
                        net.minecraft.world.entity.MobSpawnType.TRIGGERED);
                if (guard != null) guard.setTarget(p);
            }
            p.displayClientMessage(Component.literal("Стража гробницы пробудилась!").withStyle(ChatFormatting.DARK_RED), true);
        }
        return InteractionResult.CONSUME;
    }

    private static Item item(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(DndMod.id(id));
    }

    private static void give(ServerPlayer p, Item item, int count) {
        p.getInventory().placeItemBackInInventory(new ItemStack(item, count));
    }
}
