package com.jpigeon.ridebattleparallelworlds.common.rider.ryuki.armor;

import com.jpigeon.ridebattlelib.common.api.RideBattleAPI;
import com.jpigeon.ridebattlelib.server.event.SkillEvent;
import com.jpigeon.ridebattleparallelworlds.common.rider.RiderSkills;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public class DragClawItem extends Item {
    public DragClawItem(Properties properties) {
        super(properties);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand usedHand) {
        RideBattleAPI.triggerSkill(player, RiderSkills.DRAG_CLAW_FIRE, SkillEvent.SkillTriggerType.WEAPON);

        ItemStack stack = player.getItemInHand(usedHand);
        player.getCooldowns().addCooldown(this, 300);

        return InteractionResultHolder.success(stack);
    }
}
