package com.taczcombatanims.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 把原版 {@link ModelPart} 手臂摆到「从肩膀指向目标点」的朝向。
 *
 * <p>移植自 tacz_first_to_third 的 {@code ArmFit.lay}（MIT）：手臂默认指向 -Z（由 rotation 的四元数
 * 反解欧拉角），肩点略微朝目标方向挪 2px 以避免从躯干里穿出来。坐标单位是模型格（1 = 16 像素）。
 */
public final class ArmFit {
    private ArmFit() {
    }

    public static void lay(@Nullable ModelPart arm, @Nullable ModelPart sleeve,
                           Vector3f shoulder, Vector3f target,
                           @Nullable Vector3f twistFrom, @Nullable Vector3f twistTo,
                           float gripTwist, float roll) {
        if (arm == null) {
            return;
        }
        Vector3f dir = new Vector3f(target).sub(shoulder);
        float len = dir.length();
        if (!(len > 1.0E-6F) || !Float.isFinite(len)) {
            return;
        }
        dir.div(len);
        Vector3f pos = new Vector3f(shoulder).fma(0.125F, dir).mul(16.0F);
        Quaternionf q = rotation(dir);
        float twist = 0.0F;
        if (twistFrom != null && twistTo != null && gripTwist > 0.0F) {
            float a = twist(q, dir, twistFrom);
            float b = twist(q, dir, twistTo);
            twist = Mth.clamp((float) Math.IEEEremainder(a - b, Math.PI * 2.0), -1.5707964F, 1.5707964F)
                    * Math.min(gripTwist, 1.0F);
        }
        if (roll != 0.0F && twistFrom != null) {
            Vector3f rotated = new Quaternionf().rotationZ(-roll).transform(new Vector3f(twistFrom));
            float a = twist(q, dir, twistFrom);
            float b = twist(q, dir, rotated);
            twist = Mth.clamp(twist + (float) Math.IEEEremainder(a - b, Math.PI * 2.0),
                    -1.5707964F, 1.5707964F);
        }
        if (twist != 0.0F && Float.isFinite(twist)) {
            q.rotationAxis(twist, dir.x, dir.y, dir.z).mul(q);
        }
        Matrix3f m = new Matrix3f().set(q);
        float xRot = (float) Math.asin(Mth.clamp(-m.m02, -1.0F, 1.0F));
        float yRot;
        float zRot;
        if (Math.abs(m.m02) < 0.999999F) {
            yRot = (float) Math.atan2(m.m12, m.m22);
            zRot = (float) Math.atan2(m.m01, m.m00);
        } else {
            yRot = 0.0F;
            zRot = (float) Math.atan2(-m.m10, m.m11);
        }
        if (!Float.isFinite(pos.x) || !Float.isFinite(pos.y) || !Float.isFinite(pos.z)
                || !Float.isFinite(xRot) || !Float.isFinite(yRot) || !Float.isFinite(zRot)) {
            return;
        }
        arm.x = pos.x;
        arm.y = pos.y;
        arm.z = pos.z;
        arm.xRot = xRot;
        arm.yRot = yRot;
        arm.zRot = zRot;
        if (sleeve != null) {
            float sx = sleeve.xScale;
            float sy = sleeve.yScale;
            float sz = sleeve.zScale;
            sleeve.copyFrom(arm);
            sleeve.xScale = sx;
            sleeve.yScale = sy;
            sleeve.zScale = sz;
        }
    }

    private static float twist(Quaternionf q, Vector3f dir, Vector3f axis) {
        Vector3f perp = new Vector3f(axis);
        perp.fma(-perp.dot(dir), dir);
        if (perp.lengthSquared() <= 1.0E-6F) {
            return 0.0F;
        }
        perp.normalize();
        Vector3f x = q.transform(new Vector3f(1.0F, 0.0F, 0.0F));
        return (float) Math.atan2(new Vector3f(x).cross(perp).dot(dir), x.dot(perp));
    }

    private static Quaternionf rotation(Vector3f dir) {
        return new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, -1.0F), dir).rotateX(-1.5707964F);
    }
}
