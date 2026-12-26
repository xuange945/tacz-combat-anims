package com.taczcombatanims.mixin;

import com.tacz.guns.api.client.animation.statemachine.LuaAnimationStateMachine;
import com.tacz.guns.client.animation.statemachine.ItemAnimationStateContext;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称推进枪的状态机动画（照 tacz_first_to_third 的做法）。
 * TaCZ 在 3P 只调 visualUpdate，不会调 stateMachine.update()，状态机不会切换/推进；
 * 这里在非第一人称时补上 context 更新 + update + visualUpdate + cleanAnimationTransform。
 */
@Mixin(value = AnimateGeoItemRenderer.class, remap = false)
public abstract class AnimateGeoItemRendererMixin<M extends BedrockAnimatedModel, CTX extends ItemAnimationStateContext> {
    @Shadow
    public abstract M getModel(ItemStack stack);

    @Shadow
    public abstract LuaAnimationStateMachine<CTX> getStateMachine(ItemStack stack);

    @Shadow
    public abstract void updateContext(CTX context, ItemStack stack, Player player, float partialTick);

    @Inject(method = "visualUpdate", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$updateThirdPerson(ItemStack stack, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (!(((Object) this) instanceof GunItemRendererWrapper)) {
            try {
                if (IClientItemExtensions.of(stack.getItem()).getCustomRenderer() != (Object) this) {
                    return;
                }
            } catch (Throwable ignored) {
                return;
            }
        }
        try {
            M model = getModel(stack);
            LuaAnimationStateMachine<CTX> machine = getStateMachine(stack);
            if (model == null || machine == null || !machine.isInitialized()) {
                return;
            }
            float partialTick = mc.getFrameTime();
            machine.processContextIfExist(ctx -> updateContext(ctx, stack, player, partialTick));
            machine.update();
            machine.visualUpdate();
            model.cleanAnimationTransform();
            ci.cancel();
        } catch (Throwable ignored) {
            // 失败就退回 TaCZ 原流程
        }
    }
}
