package com.taczcombatanims.client;

import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 第三人称「手臂跟随枪动画」的状态。
 *
 * <p>只对近战枪（combat 配置 enabled + weapon_knife）生效：枪模型自带的
 * {@code lefthand_pos} / {@code righthand_pos} 定位组由枪动画驱动，第三人称时隐藏玩家模型
 * 自己的手臂，改在这些定位组处画玩家的手臂。YSM 模型不是 PlayerModel，不走这条路。
 */
public final class ThirdPersonArms {
    @Nullable
    private static volatile AbstractClientPlayer currentPlayer;
    private static volatile float partialTick;

    private ThirdPersonArms() {
    }

    /** 由 {@code PlayerRendererArmsMixin} 在渲染一个玩家前后设置。 */
    public static void beginPlayer(@Nullable AbstractClientPlayer player) {
        currentPlayer = player;
    }

    @Nullable
    public static AbstractClientPlayer currentPlayer() {
        return currentPlayer;
    }

    public static void setPartialTick(float tick) {
        partialTick = tick;
    }

    public static float currentPartialTick() {
        return partialTick;
    }

    /** 这把枪可以走第三人称回放（近战枪 + 模型有手部定位组）。 */
    public static boolean canReplay(@Nullable ItemStack stack) {
        return isReplayGun(stack) && GunModelProbe.hasArmLocators(stack);
    }

    /** 当前正在渲染的枪是不是启用了本功能的近战枪。 */
    public static boolean isReplayGun(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && CombatAnimRegistry.isMeleeWeaponItem(stack);
    }

    /** 这把枪能不能走「隐藏原手臂 + 在定位组画手臂」这条路。 */
    public static boolean canDrawArms(@Nullable AbstractClientPlayer player) {
        return player != null
                && isReplayGun(player.getMainHandItem())
                && GunModelProbe.hasArmLocators(player.getMainHandItem());
    }
}
