package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.model.IFunctionalRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 挂在枪模型 {@code lefthand_pos} / {@code righthand_pos} 节点上的渲染器：
 * 第一人称时转交 TaCZ 原来的手部渲染器（原样保留第一人称手），
 * 第三人称时改画玩家自己的手臂 —— 于是第三人称手臂跟着枪的动画走。
 */
public final class ArmRender implements IFunctionalRenderer {
    private final BedrockAnimatedModel model;
    private final HumanoidArm arm;
    @org.jetbrains.annotations.Nullable
    private final IFunctionalRenderer original;

    public ArmRender(BedrockAnimatedModel model, HumanoidArm arm,
                     @org.jetbrains.annotations.Nullable IFunctionalRenderer original) {
        this.model = model;
        this.arm = arm;
        this.original = original;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED_DRAW = new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean LOGGED_GATE = new java.util.concurrent.atomic.AtomicBoolean(false);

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
        boolean replay = ThirdPersonArms.isReplayGun(ThirdPersonArms.currentGun());
        if (!replay) {
            var cp = ThirdPersonArms.currentPlayer();
            if (cp != null) {
                replay = ThirdPersonArms.isReplayGun(cp.getMainHandItem());
            }
        }
        if (!replay) {
            if (LOGGED_GATE.compareAndSet(false, true)) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] ArmRender 3P gate=false (context={}, currentGun={})",
                        context, ThirdPersonArms.currentGun() == null ? "null" : ThirdPersonArms.currentGun().getItem());
            }
            return;
        }
        try {
            PoseStack stack = new PoseStack();
            stack.last().pose().mul(poseStack.last().pose());
            stack.last().normal().mul(poseStack.last().normal());
            stack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            MultiBufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            if (LOGGED_DRAW.compareAndSet(false, true)) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] ArmRender 3P draw arm={} context={}", arm, context);
            }
            PlayerArmRenderer.render(arm, stack, light, buffers);
        } catch (Throwable ignored) {
            // 画手臂失败不影响枪渲染
        }
    }
}
