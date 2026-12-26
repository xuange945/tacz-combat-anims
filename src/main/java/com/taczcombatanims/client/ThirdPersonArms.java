package com.taczcombatanims.client;

import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 第三人称「手臂跟随枪动画」的开关与上下文。
 *
 * <p>只对近战枪（combat 配置 enabled + weapon_knife）生效：这类枪的枪模型自带
 * {@code lefthand_pos} / {@code righthand_pos} 定位组，由枪动画的 {@code lefthand}/{@code righthand}
 * 骨骼驱动。第三人称时我们隐藏玩家模型自己的手臂，改在定位组处按第一人称同样的方式画手臂，
 * 于是手臂跟着枪的动画走。YSM 模型不是 PlayerModel，不走这条路径。
 */
public final class ThirdPersonArms {
    @Nullable
    private static volatile ItemStack currentGun;
    @Nullable
    private static volatile AbstractClientPlayer currentPlayer;

    private ThirdPersonArms() {
    }

    public static void begin(@Nullable ItemStack stack) {
        currentGun = stack == null ? null : stack.copy();
    }

    public static void clear() {
        currentGun = null;
    }

    public static void beginPlayer(@Nullable AbstractClientPlayer player) {
        currentPlayer = player;
    }

    @Nullable
    public static AbstractClientPlayer currentPlayer() {
        return currentPlayer;
    }

    @Nullable
    public static ItemStack currentGun() {
        return currentGun;
    }

    /** 当前正在渲染的枪是不是启用了本功能的近战枪。 */
    public static boolean isReplayGun(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && CombatAnimRegistry.isMeleeWeaponItem(stack);
    }

    /** 渲染该玩家时是否应该隐藏玩家模型自带的手臂（改由定位组画）。 */
    public static boolean shouldHideArms(AbstractClientPlayer player) {
        if (player == null || !isReplayGun(player.getMainHandItem())) {
            return false;
        }
        // 模型里没有手部定位组的枪不隐藏（否则手臂消失、又画不出来）
        if (!GunModelProbe.hasArmLocators(player.getMainHandItem())) {
            return false;
        }
        // 第一人称视角下自己：本地玩家模型不会被画成 3P 身体（第一人称手由 TaCZ 画）
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        return true;
    }
}
