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
 * Draws the local player's own leg (vanilla skin) at a gun model anchor node.
 *
 * <p>TaCZ draws the player's hands itself, from the {@code lefthand_pos} / {@code righthand_pos}
 * nodes through its own {@code RenderHelper.renderFirstPersonArm}, but it ships <em>no</em> leg
 * equivalent: there is no leg constant in {@code GunModelConstant} and no leg renderer in
 * {@code com.tacz.guns.client.model.functional}. Yes Steve Model does not expose a leg locator
 * either, so a gun pack cannot animate legs at all today.
 *
 * <p><b>Do not call {@code com.tacz.guns.util.RenderHelper} (or any other TaCZ {@code util} /
 * internal class) from here.</b> 1.2.0 called {@code RenderHelper.endBatch(buffers)} — a method
 * that only exists in some TaCZ builds. JVM late linking hides it until the first first-person
 * shot, then it crashes the render thread with {@code NoSuchMethodError}. Everything below uses
 * vanilla APIs only, and the whole body is wrapped so a failure degrades instead of killing the game.
 *
 * <p>This renderer closes that gap the same way TaCZ renders hands: the player's skin texture is
 * read straight from {@link LocalPlayer#getSkinTextureLocation()} and drawn on a vanilla
 * {@link PlayerModel}, so it keeps working while a YSM model replaces the player renderer (YSM owns
 * the body, we only claim the leg that its model has no locator for).
 */
public final class PlayerLegRenderer {
    /** {@code PlayerModel} bakes the pants / jacket overlay parts as children of the layer root. */
    @Nullable
    private static PlayerModel model;
    @Nullable
    private static ModelPart layerRoot;
    private static boolean bakeFailed;
    /** 渲染出过一次 Throwable 之后整体停用，避免每帧刷屏、避免把游戏拖死。 */
    private static boolean renderDisabled;
    private static final java.util.concurrent.atomic.AtomicBoolean renderWarned =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private PlayerLegRenderer() {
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
            layerRoot = root;
            PlayerModel baked = new PlayerModel(root, false);
            baked.setAllVisible(false);
            model = baked;
            return baked;
        } catch (Throwable t) {
            bakeFailed = true;
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] cannot bake the player model for leg rendering", t);
            return null;
        }
    }

    /**
     * @param arm       which leg to draw
     * @param poseStack already positioned at the gun anchor node
     * @param light     packed light of the gun render pass
     */
    public static void render(HumanoidArm arm, PoseStack poseStack, int light, MultiBufferSource buffers) {
        if (renderDisabled) {
            return;
        }
        try {
            renderInner(arm, poseStack, light, buffers);
        } catch (Throwable t) {
            // 这条路径在渲染线程上跑：任何 Throwable 抛回主循环都会 FATAL 掉整个客户端。
            // 腿画不出来只是少一条腿，远好过崩游戏，所以这里整体降级并停用。
            renderDisabled = true;
            if (renderWarned.compareAndSet(false, true)) {
                TaCZCombatAnims.LOGGER.warn(
                        "[TaCZ Combat Anims] first person leg rendering failed and has been disabled "
                                + "for this session", t);
            }
        }
    }

    private static void renderInner(HumanoidArm arm, PoseStack poseStack, int light, MultiBufferSource buffers) {
        LocalPlayer player = Minecraft.getInstance().player;
        PlayerModel baked = model();
        if (player == null || baked == null) {
            return;
        }

        // A neutral stance: the anchor node decides where the leg sits, the leg itself stays straight.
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
        ModelPart leg = left ? baked.leftLeg : baked.rightLeg;
        ModelPart pants = child(layerRoot, left ? "left_pants" : "right_pants");
        if (leg == null) {
            return;
        }
        leg.visible = true;
        leg.xRot = 0.0F;
        leg.yRot = 0.0F;
        leg.zRot = 0.0F;

        ResourceLocation skin = player.getSkinTextureLocation();
        leg.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (pants != null) {
            pants.visible = true;
            pants.xRot = 0.0F;
            pants.yRot = 0.0F;
            pants.zRot = 0.0F;
            pants.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        flush(buffers);
    }

    /**
     * 1.2.0 这里写的是 {@code com.tacz.guns.util.RenderHelper.endBatch(buffers)} —— TaCZ 的内部类，
     * 只有部分构建才有这个方法（1.1.8-hotfix2 就没有），且 JVM 惰性链接让它在加载期完全不报错。
     *
     * <p>现在改成纯原版写法：TaCZ 传进来的一定是 {@code Minecraft#renderBuffers().bufferSource()}。
     * 不再依赖 TaCZ 的任何内部实现，换哪个 1.20.1 的 TaCZ 都不会因此崩溃。
     */
    private static void flush(MultiBufferSource buffers) {
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
        }
    }

    /** {@code ModelPart#getChild} throws when the name is missing; the overlay layer is optional. */
    @Nullable
    private static ModelPart child(@Nullable ModelPart root, String name) {
        if (root == null) {
            return null;
        }
        try {
            return root.getChild(name);
        } catch (Throwable t) {
            return null;
        }
    }
}
