package com.taczcombatanims.mixin;

import com.taczcombatanims.client.AnimationGate;
import com.taczcombatanims.config.CombatAnimsConfig;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.core.util.Vec3f;
import java.util.ArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 我们播附属动画期间，Player Animator 的合成只使用我们这一层。
 *
 * <p>库把每个玩家的所有动画层（TaCZ 的持枪动画、其它模组的身形动画、表情动作……）按优先级
 * 依次叠在同一个 {@link AnimationStack} 上，后叠的覆盖先叠的，没有「停用某层」的开关。
 * 这里在合成入口拦一层：登记过（{@link AnimationGate}）并且我们的层还在播时，只让我们的层
 * 参与计算，其它层这一帧被跳过 —— 等于「停掉除我们之外的所有动画」，而且不改动别人的数据，
 * 我们的层一停就自动恢复。
 *
 * <p>{@code remap = false}：这个类是第三方库的类，和 Minecraft 的混淆表无关。
 */
@Mixin(value = AnimationStack.class, remap = false)
public abstract class AnimationStackMixin {
    @Shadow
    @Final
    private ArrayList<Pair<Integer, IAnimation>> layers;

    @Inject(method = "get3DTransform", at = @At("HEAD"), cancellable = true, remap = false)
    private void taczcombat$onlyOurLayer(String partName, TransformType type, float tickDelta,
            Vec3f currentValue, CallbackInfoReturnable<Vec3f> cir) {
        if (!gatingEnabled()) {
            return;
        }
        ModifierLayer<IAnimation> ours = AnimationGate.ours(this);
        if (ours == null) {
            return;
        }
        try {
            // 第一人称且我们的层不参与第一人称时，整条链交回原版逻辑，别把别人在这一帧的变换抹掉
            if (FirstPersonMode.isFirstPersonPass() && !ours.getFirstPersonMode(tickDelta).isEnabled()) {
                return;
            }
        } catch (Throwable t) {
            return;
        }
        Vec3f value = currentValue;
        try {
            for (Pair<Integer, IAnimation> entry : layers) {
                IAnimation animation = entry.getRight();
                if (animation != ours || !animation.isActive()) {
                    continue;
                }
                value = animation.get3DTransform(partName, type, tickDelta, value);
            }
        } catch (Throwable t) {
            return;
        }
        cir.setReturnValue(value);
    }

    @Inject(method = "setupAnim", at = @At("HEAD"), cancellable = true, remap = false)
    private void taczcombat$setupOurLayerOnly(float tickDelta, CallbackInfo ci) {
        if (!gatingEnabled()) {
            return;
        }
        ModifierLayer<IAnimation> ours = AnimationGate.ours(this);
        if (ours == null) {
            return;
        }
        try {
            if (ours.isActive()) {
                ours.setupAnim(tickDelta);
            }
        } catch (Throwable ignored) {
            return;
        }
        ci.cancel();
    }

    /**
     * 1.6.2：两把锁都要开才接管合成。默认都是 false —— 1.6.0 默认开的后果是「别人的第三人称动画
     * 被整段吃掉」，很多人反馈失效，所以回退成显式可选。
     */
    private static boolean gatingEnabled() {
        try {
            CombatAnimsConfig.Common cfg = CombatAnimsConfig.COMMON;
            return cfg.suppression.get() && cfg.playerAnimatorStack.get();
        } catch (Throwable t) {
            return false;
        }
    }
}
