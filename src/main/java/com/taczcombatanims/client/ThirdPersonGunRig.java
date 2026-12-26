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
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 第三人称「回放第一人称枪动画」的骨架：
 *
 * <ol>
 *   <li>枪不再挂在原版手上：按玩家朝向/俯仰 + 固定胸前锚点摆到面前；</li>
 *   <li>从枪模型动画后的 {@code lefthand_pos} / {@code righthand_pos} 握把节点取位置；</li>
 *   <li>用 {@link ArmFit} 把玩家两条真实手臂摆过去（不再是隐藏手臂画两条假的）。</li>
 * </ol>
 */
public final class ThirdPersonGunRig {
    private ThirdPersonGunRig() {
    }

    /** 枪在玩家模型空间里的锚点（模型格，y 向下为正）。右手持枪时 x 负方向是玩家右侧。 */
    private static final float ANCHOR_X = -0.22F;
    private static final float ANCHOR_Y = 0.34F;
    private static final float ANCHOR_Z = -0.48F;
    private static final Vector3f SHOULDER_RIGHT = new Vector3f(-0.3125F, 0.125F, 0.0F);
    private static final Vector3f SHOULDER_LEFT = new Vector3f(0.3125F, 0.125F, 0.0F);

    /** 把枪摆到模型空间胸前并朝向玩家看向的方向（贴到当前 PoseStack 上）。 */
    public static void applyGunTransform(PoseStack ps, AbstractClientPlayer player, float partialTick) {
        float yawDiff = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float pitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        boolean leftHanded = player.getMainArm() == HumanoidArm.LEFT;
        float ax = leftHanded ? -ANCHOR_X : ANCHOR_X;
        ps.translate(ax, ANCHOR_Y, ANCHOR_Z);
        ps.mulPose(Axis.YP.rotationDegrees(yawDiff));
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.scale(-1.0F, -1.0F, 1.0F);
    }

    /** 把玩家两条手臂摆向枪的握把。 */
    public static void solveArms(PlayerModel<?> model, AbstractClientPlayer player, float partialTick) {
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

        Vector3f rightGrip = nodePosition(gun, "righthand_pos", gunPose);
        if (rightGrip != null) {
            ArmFit.lay(model.rightArm, model.rightSleeve, SHOULDER_RIGHT, rightGrip, null, null, 0.0F, 0.0F);
        }
        Vector3f leftGrip = nodePosition(gun, "lefthand_pos", gunPose);
        if (leftGrip != null) {
            ArmFit.lay(model.leftArm, model.leftSleeve, SHOULDER_LEFT, leftGrip, null, null, 0.0F, 0.0F);
        }
    }

    @Nullable
    private static Vector3f nodePosition(BedrockGunModel gun, String name, PoseStack base) {
        BedrockPart node = gun.getNode(name);
        if (node == null) {
            return null;
        }
        List<BedrockPart> chain = new ArrayList<>();
        for (BedrockPart p = node; p != null; p = p.getParent()) {
            chain.add(p);
        }
        PoseStack ps = new PoseStack();
        ps.last().pose().set(base.last().pose());
        for (int i = chain.size() - 1; i >= 0; i--) {
            chain.get(i).translateAndRotateAndScale(ps);
        }
       return ps.last().pose().getTranslation(new Vector3f());
    }
}
