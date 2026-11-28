package com.taczcombatanims.mixin;

import com.taczcombatanims.client.YsmAnimationBridge;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Silences exception_api_extension's YSM integration while this mod is already animating the player.
 *
 * <p>That mod decides whether to hand a gun over to Yes Steve Model with one data flag:
 *
 * <pre>{@code
 * public static boolean isYsmAnimationActive(ItemStack stack) {
 *     return "sword".equals(getYsmAnimationType(stack));   // gun data: animation_3p.ysm_animation_type
 * }
 * }</pre>
 *
 * <p>When it returns true, YSM is told the held gun is a <b>sword</b> (its item type check is forced to
 * {@code "sword"} and its "this is a gun" check is masked), so YSM plays its own melee weapon
 * animation - which outranks the animation we push through YSM's roulette entry point and visibly
 * takes the pose over.
 *
 * <p>Returning false here does <b>not</b> touch {@code is_true_melee}: the vanilla swing (and with it
 * TaCZ's melee state machine, which is what our animation mirroring follows) keeps working. Only the
 * "treat this gun as a YSM sword" part is muted, and only while one of our clips is on screen.
 *
 * <p>Targeted by name, with {@code require = 0}: no compile-time dependency and a silent no-op when
 * exception_api_extension is not installed.
 */
@Mixin(targets = "com.koei.exception_api_extension.common.GunEnchantHelper", remap = false)
public class MixinEaeYsmAnimation {
    @Inject(method = "isYsmAnimationActive", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$silenceYsmSwordMapping(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        try {
            // 默认关闭：一旦在这里返回 false，YSM 就把这把刀当【枪】，攻击时切枪械持枪动作。
            var cfg = com.taczcombatanims.config.CombatAnimsConfig.COMMON;
            if (!cfg.silenceYsmSwordMapping.get()) {
                return;
            }
            // NOTE: this must NOT require weapon_knife - a gun pack weapon that only maps YSM
            // animations (no player_animation_file) has weapon_knife=false but is still animated by us.
            // 1.6.2: 只看「本地玩家」是否正在被我们驱动。原来用全局 activeClipCount()，别人身上
            // 的一小段动画也会把这里的 YSM 剑映射一起掐掉，等于给所有玩家关掉 YSM 持械动作。
            var local = net.minecraft.client.Minecraft.getInstance().player;
            if (local != null
                    && YsmAnimationBridge.isClipActive(local)
                    && CombatAnimRegistry.hasCombatConfig(stack)) {
                cir.setReturnValue(false);
            }
        } catch (Throwable ignored) {
            // never let animation bookkeeping break another mod's check
        }
    }
}
