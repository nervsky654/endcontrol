package ru.endcontrol;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;

/** Защита №1: око Эндера не вставляется в рамку, а выскакивает и падает предметом. */
final class EyeBlocker {
    static void onUseItemOnBlock(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK) {
            return;
        }
        // На клиенте ничего не делаем: решает только сервер.
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (!held.is(Items.ENDER_EYE)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.END_PORTAL_FRAME) || state.getValue(EndPortalFrameBlock.HAS_EYE)) {
            return;
        }
        if (EndState.get(level.getServer()).isEnabled()) {
            return;
        }

        event.cancelWithResult(ItemInteractionResult.SUCCESS);

        Player player = event.getPlayer();
        ItemStack ejected = held.copyWithCount(1);
        if (player == null || !player.getAbilities().instabuild) {
            held.shrink(1);
        }

        ItemEntity item = new ItemEntity(level,
                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, ejected);
        // Подпрыгивает вверх и немного в сторону игрока, чтобы не упасть в портал.
        double dx = 0;
        double dz = 0;
        if (player != null) {
            double x = player.getX() - (pos.getX() + 0.5);
            double z = player.getZ() - (pos.getZ() + 0.5);
            double length = Math.sqrt(x * x + z * z);
            if (length > 0.001) {
                dx = x / length * 0.12;
                dz = z / length * 0.12;
            }
        }
        item.setDeltaMovement(dx, 0.3, dz);
        item.setPickUpDelay(20);
        level.addFreshEntity(item);

        level.playSound(null, pos, SoundEvents.ENDER_EYE_DEATH, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (player != null) {
            player.displayClientMessage(Component.literal("Портал в Энд отключён"), true);
        }
    }
}
