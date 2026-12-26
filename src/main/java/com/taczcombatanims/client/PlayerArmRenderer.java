package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import org.jetbrains.annotations.Nullable;

/**
 * 在枪模型的手部定位组处画玩家的手臂（皮肤取自正在渲染的玩家）。
 */
public final class PlayerArmRenderer {
    @Nullable
    private static PlayerModel model;
    private static boolean bakeFailed;
    private static boolean disabled;
    private static final java.util.concurrent.atomic.AtomicBoolean WARNED =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private PlayerArmRenderer() {
    }

    @Nullable
    private static PlayerModel model() {
        if (model != null || bakeFailed) {
            return model;
        }
        try {
            ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
            PlayerModel baked = new PlayerModel(root, false);
            baked.setAllVisible(false);
            model = baked;
        } catch (Throwable t) {
            bakeFailed = true;
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] cannot bake the player model for arm rendering", t);
        }
        return model;
    }

    public static void render(AbstractClientPlayer player, HumanoidArm arm, PoseStack poseStack,
                              int light, MultiBufferSource buffers) {
        if (disabled || player == null) {
            return;
        }
        try {
            renderInner(player, arm, poseStack, light, buffers);
        } catch (Throwable t) {
            disabled = true;
            if (WARNED.compareAndSet(false, true)) {
                TaCZCombatAnims.LOGGER.warn(
                        "[TaCZ Combat Anims] third person arm rendering failed and has been disabled for this session", t);
            }
        }
    }

    private static void renderInner(AbstractClientPlayer player, HumanoidArm arm, PoseStack poseStack,
                                    int light, MultiBufferSource buffers) {
        PlayerModel baked = model();
        if (baked == null) {
            return;
        }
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
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light,
                    OverlayTexture.NO_OVERLAY);
        }
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
        }
    }
}
