package com.taczcombatanims.mixin;

import com.taczcombatanims.client.ThirdPersonArms;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称手持近战枪时，隐藏玩家模型自己的两条手臂：
 * 手臂改由枪模型的 {@code lefthand_pos} / {@code righthand_pos} 定位组绘制
 * （{@code ArmRender}），从而跟随枪的动画（挥刀、出拳、换弹……）。
 */
@Mixin(value = HumanoidModel.class, remap = false)
public abstract class HumanoidModelArmMixin<T extends LivingEntity> {
    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED = new java.util.concurrent.atomic.AtomicBoolean(false);

    @Inject(method = "m_6973_(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"), require = 0)
    private void ca$hideArmsForThirdPersonReplay(T entity, float limbSwing, float limbSwingAmount,
                                                float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        Object self = this;
        if (self instanceof PlayerModel<?> model && entity instanceof AbstractClientPlayer player
                && ThirdPersonArms.shouldHideArms(player)) {
            if (LOGGED.compareAndSet(false, true)) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] third person arms hidden for {}", player.getName().getString());
            }
            model.rightArm.visible = false;
            model.leftArm.visible = false;
            model.rightSleeve.visible = false;
            model.leftSleeve.visible = false;
        }
    }
}
