package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import org.jetbrains.annotations.Nullable;

/**
 * 在枪模型的手部定位组处画玩家自己的手臂（玩家皮肤）。
 *
 * <p>和 {@link PlayerLegRenderer} 一样：读本地玩家皮肤、用烘焙的原版 {@link PlayerModel} 画一只手臂。
 * 不同点是这条手臂是在第三人称（手持枪渲染）里调用的，所以调用方（{@code ArmRender}）只在
 * 第三人称上下文调用它。
 */
public final class PlayerArmRenderer {
    @Nullable
    private static PlayerModel model;
    private static boolean bakeFailed;
    private static boolean renderDisabled;
    private static final java.util.concurrent.atomic.AtomicBoolean warned =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private PlayerArmRenderer() {
    }

    @Nullable
    private static PlayerModel model() {
        if (model != null) {
            return model;
        }
        if (bakeFailed) {
            return null;
        }
        try {
            ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
            PlayerModel baked = new PlayerModel(root, false);
            baked.setAllVisible(false);
            model = baked;
            return baked;
        } catch (Throwable t) {
            bakeFailed = true;
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] cannot bake the player model for arm rendering", t);
            return null;
        }
    }

    public static void render(HumanoidArm arm, PoseStack poseStack, int light, MultiBufferSource buffers) {
        if (renderDisabled) {
            return;
        }
        try {
            renderInner(arm, poseStack, light, buffers);
        } catch (Throwable t) {
            renderDisabled = true;
            if (warned.compareAndSet(false, true)) {
                TaCZCombatAnims.LOGGER.warn(
                        "[TaCZ Combat Anims] third person arm rendering failed and has been disabled for this session", t);
            }
        }
    }

    private static void renderInner(HumanoidArm arm, PoseStack poseStack, int light, MultiBufferSource buffers) {
        LocalPlayer player = Minecraft.getInstance().player;
        PlayerModel baked = model();
        if (player == null || baked == null) {
            return;
        }
        baked.young = false;
        baked.crouching = false;
        baked.riding = false;
        baked.swimAmount = 0.0F;
        baked.attackTime = 0.0F;
        baked.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        baked.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        baked.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        baked.setAllVisible(false);

        boolean left = arm == HumanoidArm.LEFT;
        ModelPart part = left ? baked.leftArm : baked.rightArm;
        ModelPart sleeve = left ? baked.leftSleeve : baked.rightSleeve;
        part.visible = true;
        part.xRot = 0.0F;
        part.yRot = 0.0F;
        part.zRot = 0.0F;

        ResourceLocation skin = player.getSkinTextureLocation();
        part.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (sleeve != null) {
            sleeve.visible = true;
            sleeve.xRot = 0.0F;
            sleeve.yRot = 0.0F;
            sleeve.zRot = 0.0F;
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
        }
    }
}
