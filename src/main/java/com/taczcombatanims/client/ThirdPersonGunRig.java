package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.resource.GunDisplayInstance;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 第三人称「回放第一人称枪动画」的骨架（移植自 tacz_first_to_third）：
 * <ol>
 *   <li>枪按参考 mod 的 gunScale / toHead 变换摆到角色身前；</li>
 *   <li>用 armFrame（root⁻¹ · gunMatrix · Rz(π) · Translate(shoulderPivot)）把握把节点
 *       变换到「手臂局部坐标系」；</li>
 *   <li>握把目标 = armFrame · HOLD(0,0.625,0)，肩点 = 目标 − 0.75·armFrame·(0,1,0)；</li>
 *   <li>交给 {@link ArmFit} 写入真实 PlayerModel 手臂。</li>
 * </ol>
 */
public final class ThirdPersonGunRig {
    private ThirdPersonGunRig() {
    }

    /** 参考 mod HandRig.HOLD。 */
    private static final Vector3f HOLD = new Vector3f(0.0F, 0.625F, 0.0F);
    private static final Vector3f SHOULDER_RIGHT = new Vector3f(-0.3125F, 0.125F, 0.0F);
    private static final Vector3f SHOULDER_LEFT = new Vector3f(0.3125F, 0.125F, 0.0F);
    private static final float GUN_SCALE = 0.605F;

    /** 把枪摆到模型空间（贴到当前 PoseStack 上）。 */
    public static void applyGunTransform(PoseStack ps, AbstractClientPlayer player, float partialTick) {
        ps.scale(GUN_SCALE, GUN_SCALE, GUN_SCALE);
        ps.mulPose(Axis.YP.rotationDegrees(yawDiff(player, partialTick)));
        ps.mulPose(Axis.XP.rotationDegrees(pitch(player, partialTick)));
        ps.scale(-1.0F, -1.0F, 1.0F);
        ps.translate(0.0F, 1.5F, 0.0F);
        ps.mulPose(Axis.ZP.rotationDegrees(180.0F));
    }

    private static float yawDiff(AbstractClientPlayer player, float partialTick) {
        return Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
    }

    private static float pitch(AbstractClientPlayer player, float partialTick) {
        return Mth.lerp(partialTick, player.xRotO, player.getXRot());
    }

    /** root = 渲染玩家时的 PoseStack 根矩阵（LivingEntityRenderer 中设完变换后的矩阵）。 */
    public static void solveArms(PlayerModel<?> model, AbstractClientPlayer player, float partialTick, Matrix4f root) {
        ItemStack stack = player.getMainHandItem();
        if (!ThirdPersonArms.canReplay(stack)) {
            return;
        }
        GunDisplayInstance display = TimelessAPI.getGunDisplay(stack).orElse(null);
        if (display == null) {
            return;
        }
        BedrockGunModel gun = display.getGunModel();
        if (gun == null) {
            return;
        }
        PoseStack gunPose = new PoseStack();
        applyGunTransform(gunPose, player, partialTick);
        Matrix4f gunLocal = gunPose.last().pose();
        Matrix4f gunMatrix = new Matrix4f(root).mul(gunLocal);

        HumanoidArm mainArm = player.getMainArm();
        solveArm(model, player, mainArm, gun, gunMatrix, root);
        solveArm(model, player, mainArm.getOpposite(), gun, gunMatrix, root);
    }

    private static void solveArm(PlayerModel<?> model, AbstractClientPlayer player, HumanoidArm arm,
                                 BedrockGunModel gun, Matrix4f gunMatrix, Matrix4f root) {
        boolean right = arm == HumanoidArm.RIGHT;
        String nodeName = right ? "righthand_pos" : "lefthand_pos";
        Matrix4f gripMatrix = nodeMatrix(gun, nodeName, gunMatrix);
        if (gripMatrix == null) {
            return;
        }
        ModelPart part = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        // 固定肩部 pivot（单位像素，同 HumanoidModel 初始 PartPose）；不能用 part.x/y/z，
        // 因为 ArmFit 上一帧已经把 x/y/z 改成摆臂后的位置了。
        Vector3f pivot = right ? new Vector3f(-5.0F, 2.0F, 0.0F) : new Vector3f(5.0F, 2.0F, 0.0F);
        Matrix4f frame = armFrame(gripMatrix, root, pivot);
        Vector3f target = frame.transformPosition(new Vector3f(HOLD));
        Vector3f dir = frame.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        if (!finite(target) || !finite(dir) || dir.lengthSquared() <= 1.0E-8F) {
            return;
        }
        dir.normalize();
        // ArmSwing.solve（默认不摆臂）: 肩 = 目标 - 0.75 * 方向
        Vector3f shoulder = new Vector3f(target).fma(-0.75F, dir);
        ArmFit.lay(part, sleeve, shoulder, target, null, null, 0.0F, 0.0F);
    }

    /** 参考 HandRig.armFrame：root⁻¹ · matrix · Rz(π) · Translate(pivot/16)。 */
    private static Matrix4f armFrame(Matrix4f matrix, Matrix4f root, Vector3f pivot) {
        Matrix4f frame = new Matrix4f(root).invert();
        frame.mul(matrix);
        frame.rotateZ((float) Math.PI);
        frame.translate(pivot.x / 16.0F, pivot.y / 16.0F, pivot.z / 16.0F);
        return frame;
    }

    @Nullable
    public static Matrix4f nodeMatrix(BedrockGunModel gun, String name, Matrix4f base) {
        BedrockPart node = gun.getNode(name);
        if (node == null) {
            return null;
        }
        List<BedrockPart> chain = new ArrayList<>();
        for (BedrockPart p = node; p != null; p = p.getParent()) {
            chain.add(p);
        }
        PoseStack ps = new PoseStack();
        ps.last().pose().set(base);
        for (int i = chain.size() - 1; i >= 0; i--) {
            chain.get(i).translateAndRotateAndScale(ps);
        }
        return new Matrix4f(ps.last().pose());
    }

    private static boolean finite(Vector3f v) {
        return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
    }
}
