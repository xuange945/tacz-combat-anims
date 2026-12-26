package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.client.model.IFunctionalRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.jetbrains.annotations.Nullable;

/**
 * 挂在枪模型 {@code lefthand_pos} / {@code righthand_pos} 节点上的渲染器：
 * 第一人称时转交 TaCZ 原来的手部渲染器（原样保留第一人称手）；
 * 第三人称时在定位组处画玩家自己的手臂，手臂就跟着枪的动画走。
 */
public final class ArmRender implements IFunctionalRenderer {
    private static final java.util.concurrent.atomic.AtomicBoolean ACTIVE_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean FAIL_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private final HumanoidArm arm;
    @Nullable
    private final IFunctionalRenderer original;

    public ArmRender(HumanoidArm arm, @Nullable IFunctionalRenderer original) {
        this.arm = arm;
        this.original = original;
    }

    @Override
    public void render(PoseStack poseStack, VertexConsumer buffer, ItemDisplayContext context, int light, int overlay) {
        if (context.firstPerson()) {
            if (original != null) {
                original.render(poseStack, buffer, context, light, overlay);
            }
            return;
        }
        if (context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }
        AbstractClientPlayer player = ThirdPersonArms.currentPlayer();
        if (!ThirdPersonArms.canDrawArms(player)) {
            return;
        }
        try {
            PoseStack stack = new PoseStack();
            stack.last().pose().mul(poseStack.last().pose());
            stack.last().normal().mul(poseStack.last().normal());
            stack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            MultiBufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            if (ACTIVE_LOGGED.compareAndSet(false, true)) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] third person arm replay active ({} arm, {})", arm, context);
            }
            PlayerArmRenderer.render(player, arm, stack, light, buffers);
        } catch (Throwable t) {
            if (FAIL_LOGGED.compareAndSet(false, true)) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.warn(
                        "[TaCZ Combat Anims] third person arm render failed", t);
            }
        }
    }
}
