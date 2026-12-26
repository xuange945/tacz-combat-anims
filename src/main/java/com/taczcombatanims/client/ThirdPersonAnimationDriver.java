package com.taczcombatanims.client;

import com.tacz.guns.api.client.animation.statemachine.LuaAnimationStateMachine;
import com.tacz.guns.client.animation.statemachine.ItemAnimationStateContext;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

/**
 * 第三人称推进 TaCZ 枪的状态机动画（tacz_first_to_third 的 AnimateGeoItemRendererMixin 等价物）。
 *
 * <p>TaCZ 自己的 {@code TickAnimationEvent.tickAnimation(RenderTickEvent)} 在第三人称只调
 * {@code visualUpdate()}（应用当前帧的动画变换），不调 {@code stateMachine.update()}，状态机永远停在
 * 上一个状态、输入也不会被处理。这里在每帧渲染前补上 context 更新 + update + visualUpdate +
 * cleanAnimationTransform，所有 AnimateGeoItemRenderer 枪（原版枪、本包枪）通吃。
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ThirdPersonAnimationDriver {
    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED_OK =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED_FAIL =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private ThirdPersonAnimationDriver() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return;
        }
        try {
            BlockEntityWithoutLevelRenderer custom = IClientItemExtensions.of(stack.getItem()).getCustomRenderer();
            if (custom == null || !AnimateGeoItemRenderer.class.isAssignableFrom(custom.getClass())) {
                return;
            }
            AnimateGeoItemRenderer renderer = (AnimateGeoItemRenderer) custom;
            @SuppressWarnings("rawtypes")
            LuaAnimationStateMachine machine = renderer.getStateMachine(stack);
            if (machine == null) {
                return;
            }
            float partialTick = event.renderTickTime;
            if (!machine.isInitialized()) {
                renderer.tryInit(stack, player, partialTick);
                machine = renderer.getStateMachine(stack);
                if (machine == null || !machine.isInitialized()) {
                    return;
                }
            }
            @SuppressWarnings("rawtypes")
            LuaAnimationStateMachine finalMachine = machine;
            finalMachine.processContextIfExist(ctx -> {
                try {
                    //noinspection unchecked
                    renderer.updateContext((ItemAnimationStateContext) ctx, stack, player, partialTick);
                } catch (Throwable t) {
                    if (LOGGED_FAIL.compareAndSet(false, true)) {
                        TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] 3P updateContext failed", t);
                    }
                }
            });
            finalMachine.update();
            finalMachine.visualUpdate();
            BedrockAnimatedModel model = renderer.getModel(stack);
            if (model != null) {
                model.cleanAnimationTransform();
            }
            if (LOGGED_OK.compareAndSet(false, true)) {
                TaCZCombatAnims.LOGGER.info("[TaCZ Combat Anims] third person gun animation driver active for {}",
                        stack.getItem());
            }
        } catch (Throwable t) {
            if (LOGGED_FAIL.compareAndSet(false, true)) {
                TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] 3P animation driver failed", t);
            }
        }
    }
}
