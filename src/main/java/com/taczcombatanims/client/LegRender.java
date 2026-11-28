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
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Leg counterpart of TaCZ's {@code LeftHandRender} / {@code RightHandRender}.
 *
 * <p>Registered on the {@code leftleg_pos} / {@code rightleg_pos} nodes of a gun model. The node is
 * a normal {@code FunctionalBedrockPart}, so whatever the gun animation does to it (including its
 * parent chain) is already applied to the {@link PoseStack} when this renderer is called; the pose
 * matrix is copied out and the actual leg is drawn later through
 * {@link BedrockAnimatedModel#delegateRender} so the model's own buffer batch is not disturbed -
 * exactly the dance TaCZ's hand renderer performs.
 *
 * <p><b>Only the 5-argument {@link IFunctionalRenderer#render} is overridden on purpose.</b>
 * Some TaCZ builds (e.g. the 1023 line) add a {@code default} 6-argument overload that takes a
 * {@link MultiBufferSource}; others (e.g. 1.1.8-hotfix2, which players run) do not have it at all,
 * and overriding it there simply fails to compile. The {@code default} overload just delegates to
 * the 5-argument one, so implementing only the latter is behaviourally identical on every build -
 * and keeps this class free of any version-specific TaCZ surface.
 */
public final class LegRender implements IFunctionalRenderer {
    private final BedrockAnimatedModel model;
    private final HumanoidArm arm;

    public LegRender(BedrockAnimatedModel model, HumanoidArm arm) {
        this.model = model;
        this.arm = arm;
    }

    @Override
    public void render(PoseStack poseStack, VertexConsumer buffer, ItemDisplayContext context, int light, int overlay) {
        // TaCZ only draws hands in the first person pass, so legs follow the same rule.
        if (!context.firstPerson()) {
            return;
        }
        MultiBufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        Matrix3f normal = new Matrix3f(poseStack.last().normal());
        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        HumanoidArm side = this.arm;
        this.model.delegateRender((deferredStack, ignored, deferredContext, deferredLight, deferredOverlay) -> {
            PoseStack own = new PoseStack();
            own.last().normal().mul(normal);
            own.last().pose().mul(pose);
            PlayerLegRenderer.render(side, own, deferredLight, buffers);
        });
    }
}
