package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tacz.guns.client.renderer.entity.EntityBulletRenderer;
import com.tacz.guns.entity.EntityKineticBullet;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockAmmoModel;
import com.tacz.guns.client.resource.index.ClientAmmoIndex;
import com.taczcombatanims.combat.BulletEffectRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 特效子弹：ammo id 命中 {@code combat/bullet_effects.json} 的子弹不画 TaCZ 的子弹模型，
 * 改画一张贴图（一张 quad，可多帧），位置/朝向由表里的 mode / angle 决定。
 *
 * <p>没装本 mod、或者表里没有这个 ammo 时，这里直接 return，TaCZ 原渲染完全不变。
 */
@Mixin(value = EntityBulletRenderer.class, remap = false)
public abstract class EntityBulletRendererMixin {
    private static final java.util.Set<String> LOGGED_DRAW = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> LOGGED_MISS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> LOGGED_FAIL = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Inject(method = "render(Lcom/tacz/guns/entity/EntityKineticBullet;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$renderBulletEffect(EntityKineticBullet bullet, float entityYaw, float partialTicks,
                                       PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                       CallbackInfo ci) {
        ResourceLocation ammoId = null;
        try {
            ammoId = bullet.getAmmoId();
            BulletEffectRegistry.Effect effect = BulletEffectRegistry.of(ammoId);
            if (effect == null) {
                if (ammoId != null && ammoId.getPath().contains("tianshaxing_fx") && LOGGED_MISS.add(ammoId.getPath())) {
                    com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                            "[BulletEffect] client has bullet {} but no effect entry (registry size={})",
                            ammoId, BulletEffectRegistry.size());
                }
                return;
            }
            if (LOGGED_DRAW.add(ammoId.getPath())) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.info(
                        "[BulletEffect] client rendering effect bullet: ammo={} owner={} tick={} yaw={} xRot={}",
                        ammoId, bullet.getOwner() == null ? "null" : bullet.getOwner().getName().getString(),
                        bullet.tickCount, bullet.getYRot(), bullet.getXRot());
            }
            renderEffect(bullet, effect, partialTicks, poseStack, buffer, packedLight);
            ci.cancel();
        } catch (Throwable t) {
            if (ammoId != null && ammoId.getPath().contains("tianshaxing_fx") && LOGGED_FAIL.add(ammoId.getPath())) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.warn("[BulletEffect] client effect render failed for " + ammoId, t);
            }
            // 画特效失败就退回 TaCZ 原渲染，不要崩
        }
    }

    private static void renderEffect(EntityKineticBullet bullet, BulletEffectRegistry.Effect effect,
                                     float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                                     int packedLight) {
        Vec3 bulletPos = bullet.getPosition(partialTicks);
        if (effect.useAmmoModel()) {
            ClientAmmoIndex index = TimelessAPI.getClientAmmoIndex(bullet.getAmmoId()).orElse(null);
            if (index != null) {
                BedrockAmmoModel ammoModel = index.getAmmoEntityModel();
                ResourceLocation tex = index.getAmmoEntityTextureLocation();
                if (ammoModel != null && tex != null) {
                    // 真正的镜头朝向面片（billboard）：先抵消 poseStack 里已经乘上的相机旋转，
                    // 之后按相机坐标系摆放，无论第一/第三人称、往哪看都正对镜头。
                    // 模型自身的 UV 是镜像的（贴图右方 = 模型 -X），scale(-1,1,1) 把它翻正。
                    // 固定角度 = 面片内逆时针旋转（抬头为正、低头为负）。
                    float angle = -bullet.getXRot();
                    Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                    Quaternionf camInv = new Quaternionf()
                            .rotationX((float) Math.toRadians(cam.getXRot()))
                            .rotateY((float) Math.toRadians(cam.getYRot() + 180.0F));
                    camInv.conjugate();
                    poseStack.pushPose();
                    poseStack.mulPose(camInv);
                    // 实体就在玩家原点时与第一人称镜头深度为 0，往前推 1 格保证可见
                    poseStack.translate(0.0F, 0.0F, -1.0F);
                    poseStack.scale(-1.0F, 1.0F, 1.0F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees(angle));
                    ammoModel.render(poseStack, ItemDisplayContext.GROUND,
                            RenderType.entityCutoutNoCull(tex), packedLight, OverlayTexture.NO_OVERLAY);
                    poseStack.popPose();
                    return;
                }
            }
        }
        Entity owner = bullet.getOwner();
        Vec3 worldPos;
        if (effect.mode() == BulletEffectRegistry.Mode.FOLLOW) {
            Vec3 base = owner != null ? owner.getPosition(partialTicks) : bulletPos;
            float yaw = owner != null ? owner.getViewYRot(partialTicks) : 0f;
            double yr = Math.toRadians(yaw);
            // 本地轴：x=右, y=上, z=前（见文档）
            Vec3 right = new Vec3(-Math.cos(yr), 0.0, -Math.sin(yr));
            Vec3 forward = new Vec3(-Math.sin(yr), 0.0, Math.cos(yr));
            worldPos = base
                    .add(right.scale(effect.offset()[0]))
                    .add(0.0, effect.offset()[1], 0.0)
                    .add(forward.scale(effect.offset()[2]));
        } else {
            // 固定：offset 按世界坐标的 (x, y, z)
            worldPos = bulletPos.add(effect.offset()[0], effect.offset()[1], effect.offset()[2]);
        }
        // 当前 poseStack 的原点在子弹位置（EntityRenderer 已经平移过），补上差值
        poseStack.pushPose();
        poseStack.translate(worldPos.x - bulletPos.x, worldPos.y - bulletPos.y, worldPos.z - bulletPos.z);
        Quaternionf q = new Quaternionf();
        switch (effect.angle()) {
            case CAMERA -> {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                q.set(cam.rotation());
            }
            case YAW -> {
                float yaw = bullet.getYRot();
                q.rotationYXZ(0.0f, (float) Math.toRadians(-yaw), 0.0f);
                q.rotateX((float) Math.toRadians(bullet.getXRot()));
            }
            case PITCH -> q.rotateX((float) Math.toRadians(bullet.getXRot()));
            default -> {
                Vec3 v = bullet.getDeltaMovement();
                if (v.lengthSqr() > 1e-8) {
                    q.rotateTo(new Vector3f(0f, 0f, 1f), new Vector3f((float) v.x, (float) v.y, (float) v.z).normalize());
                } else if (owner != null) {
                    Vec3 look = owner.getViewVector(partialTicks);
                    q.rotateTo(new Vector3f(0f, 0f, 1f), new Vector3f((float) look.x, (float) look.y, (float) look.z).normalize());
                }
            }
        }
        q.rotateZ((float) Math.toRadians(effect.pitch()));
        poseStack.mulPose(q);

        int frame = 0;
        if (effect.frames() > 1 && effect.fps() > 0f) {
            float t = bullet.tickCount + partialTicks;
            frame = ((int) (t * effect.fps() / 20.0f)) % effect.frames();
        }
        int cols = Math.max(1, effect.columns());
        int rows = (effect.frames() + cols - 1) / cols;
        int col = frame % cols;
        int row = frame / cols;
        float u0 = col / (float) cols;
        float u1 = (col + 1) / (float) cols;
        float v0 = row / (float) rows;
        float v1 = (row + 1) / (float) rows;
        float alpha = 1.0f;
        if (effect.fadeTicks() > 0) {
            float remain = effect.lifeTicks() - (bullet.tickCount + partialTicks);
            alpha = Math.max(0f, Math.min(1f, remain / effect.fadeTicks()));
        }
        int alphaByte = (int) (alpha * 255.0f);
        float[] tint = effect.tint();
        int cr = (int) (255 * (tint != null && tint.length > 0 ? tint[0] : 1.0f));
        int cg = (int) (255 * (tint != null && tint.length > 1 ? tint[1] : 1.0f));
        int cb = (int) (255 * (tint != null && tint.length > 2 ? tint[2] : 1.0f));

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(effect.texture()));
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        float hw = effect.width() * 0.5f;
        float hh = effect.height() * 0.5f;
        // 正面
        vc.vertex(pose, -hw, -hh, 0f).color(cr, cg, cb, alphaByte).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, 1f).endVertex();
        vc.vertex(pose, hw, -hh, 0f).color(cr, cg, cb, alphaByte).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, 1f).endVertex();
        vc.vertex(pose, hw, hh, 0f).color(cr, cg, cb, alphaByte).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, 1f).endVertex();
        vc.vertex(pose, -hw, hh, 0f).color(cr, cg, cb, alphaByte).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, 1f).endVertex();
        // 背面
        vc.vertex(pose, hw, -hh, 0f).color(cr, cg, cb, alphaByte).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, -1f).endVertex();
        vc.vertex(pose, -hw, -hh, 0f).color(cr, cg, cb, alphaByte).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, -1f).endVertex();
        vc.vertex(pose, -hw, hh, 0f).color(cr, cg, cb, alphaByte).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, -1f).endVertex();
        vc.vertex(pose, hw, hh, 0f).color(cr, cg, cb, alphaByte).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normal, 0f, 0f, -1f).endVertex();
        poseStack.popPose();
    }
}
