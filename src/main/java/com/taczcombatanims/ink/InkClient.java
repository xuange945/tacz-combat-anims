package com.taczcombatanims.ink;

/*
 * Ported from the "Shengxuan" E.G.O addon (original author: wula) into TaCZ Combat Animations.
 * Twin ink pistols: alternating white/black shots, ink butterfly trails, ink impact bursts,
 * first-person muzzle flash + shock rings, third-person dual-mesh hands, and a blood reload
 * (every reload costs 2 HP).
 */

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.client.event.BeforeRenderHandEvent;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.event.common.GunDrawEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.event.common.GunFireSelectEvent;
import com.tacz.guns.client.event.CameraSetupEvent;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.SlotModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import com.tacz.guns.entity.EntityKineticBullet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;


import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.taczcombatanims.TaCZCombatAnims;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

@Mod.EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT)
public class InkClient {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final SlotModel NATIVE_FLASH = new SlotModel(true);
    private static final Map<Integer, Flight> FLIGHTS = new LinkedHashMap<Integer, Flight>();
    private static final Deque<Wing> WINGS = new ArrayDeque<Wing>();
    private static final Deque<Hit> HITS = new ArrayDeque<Hit>();
    private static final Map<Integer, Origin> ORIGINS = new LinkedHashMap<Integer, Origin>();
    private static final Set<BedrockGunModel> INSTALLED = Collections.newSetFromMap(new WeakHashMap());
    private static final double[] FIRED = new double[]{-100.0, -100.0};
    private static final Matrix4f[] MUZZLE = new Matrix4f[]{null, null};
    private static final Vector3f[] MUZZLE_VIEW = new Vector3f[]{null, null};
    private static final double MUZZLE_LIFE = 0.36;
    private static boolean nextWhite = false;

    private static ResourceLocation tex(String s) {
        return new ResourceLocation("shengxuan", "textures/effect/" + s + ".png");
    }

    private static double time() {
        return (double)System.nanoTime() * 1.0E-9;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void draw(GunDrawEvent e) {
        if (e.getLogicalSide().isClient() && e.getEntity() == InkClient.MC.player) {
            nextWhite = false;
            InkClient.FIRED[1] = -100.0;
            InkClient.FIRED[0] = -100.0;
            InkClient.MUZZLE[1] = null;
            InkClient.MUZZLE[0] = null;
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mode(GunFireSelectEvent e) {
        if (e.getLogicalSide().isClient() && e.getShooter() == InkClient.MC.player) {
            nextWhite = false;
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fire(GunFireEvent e) {
        if (!e.getLogicalSide().isClient() || e.getShooter() != InkClient.MC.player || !InkMod.isGun(e.getGunItemStack())) {
            return;
        }
        boolean white = IClientPlayerGunOperator.fromLocalPlayer((LocalPlayer)InkClient.MC.player).getClientAimingProgress(1.0f) > 0.9f || nextWhite;
        nextWhite = !white;
        int i = white ? 1 : 0;
        InkClient.FIRED[i] = InkClient.time();
        InkClient.MUZZLE[i] = null;
        InkThirdPerson.shot(InkClient.MC.player.getId(), white);
        if (MUZZLE_VIEW[i] != null) {
            GunItemRendererWrapper.muzzleRenderOffset.set((Vector3fc)MUZZLE_VIEW[i]);
        }
        InkMod.LOG.info("[Ink] local shot side={}", (Object)(white ? "white" : "black"));
    }

    @SubscribeEvent
    public static void hand(BeforeRenderHandEvent e) {
        if (InkClient.MC.player == null || !InkMod.isGun(InkClient.MC.player.getMainHandItem())) {
            return;
        }
        TimelessAPI.getGunDisplay((ItemStack)InkClient.MC.player.getMainHandItem()).ifPresent(d -> {
            BedrockGunModel model = d.getGunModel();
            if (model == null || !INSTALLED.add(model)) {
                return;
            }
            for (int s = 0; s < 2; ++s) {
                int side = s;
                model.setFunctionalRenderer(s == 0 ? "ink_black" : "ink_white", part -> (ps, vc, ctx, light, overlay) -> {
                    if (!ctx.firstPerson()) {
                        return;
                    }
                    Matrix4f m = ps.last().pose();
                    double itemFov = CameraSetupEvent.ITEM_MODEL_FOV_DYNAMICS.get();
                    double worldFov = CameraSetupEvent.WORLD_FOV_DYNAMICS.get();
                    float ratio = (float)(Math.tan(Math.toRadians(itemFov / 2.0)) / Math.tan(Math.toRadians(worldFov / 2.0)));
                    InkClient.MUZZLE_VIEW[side] = new Vector3f(m.m30(), m.m31(), m.m32() * ratio);
                    double age = InkClient.time() - FIRED[side];
                    if (age < 0.0 || age > 0.36) {
                        return;
                    }
                    if (MUZZLE[side] == null) {
                        InkClient.MUZZLE[side] = new Matrix4f((Matrix4fc)ps.last().pose());
                    }
                    Matrix4f captured = new Matrix4f((Matrix4fc)MUZZLE[side]);
                    model.delegateRender((p, v, c, l, o) -> {
                        PoseStack copy = new PoseStack();
                        copy.mulPoseMatrix(captured);
                        InkClient.muzzle(copy, side, age);
                    });
                });
                model.setFunctionalRenderer(s == 0 ? "ink_hand_black" : "ink_hand_white", part -> (ps, vc, ctx, light, overlay) -> {
                    if (!ctx.firstPerson() || !model.getRenderHand()) {
                        return;
                    }
                    Matrix4f captured = new Matrix4f((Matrix4fc)ps.last().pose());
                    model.delegateRender((p, v, c, l, o) -> {
                        PoseStack copy = new PoseStack();
                        copy.mulPoseMatrix(captured);
                        InkClient.arm(copy, side, l);
                    });
                });
            }
            for (String color : new String[]{"black", "white"}) {
                model.setFunctionalRenderer("inspect_butterfly_" + color, part -> null);
                for (String wing : new String[]{"left", "right"}) {
                    boolean left = "left".equals(wing);
                    model.setFunctionalRenderer("inspect_" + color + "_wing_" + wing, part -> (ps, vc, ctx, light, overlay) -> {
                        if (!ctx.firstPerson() || !model.getRenderHand()) {
                            return;
                        }
                        BedrockPart anchor = model.getNode("inspect_butterfly_" + color);
                        if (anchor == null || anchor.xScale < 0.015f || anchor.yScale < 0.015f || anchor.zScale < 0.015f) {
                            return;
                        }
                        Matrix4f captured = new Matrix4f((Matrix4fc)ps.last().pose());
                        model.delegateRender((p, v, c, l, o) -> {
                            PoseStack copy = new PoseStack();
                            copy.mulPoseMatrix(captured);
                            InkClient.inspectWing(copy, "white".equals(color), left);
                        });
                    });
                }
            }
            InkMod.LOG.info("[Ink] installed actual muzzle and skin-arm renderers, model={}", (Object)model.getIndexBones().size());
        });
    }

    private static void inspectWing(PoseStack ps, boolean white, boolean left) {
        float outer = (left ? 1.05f : -1.05f) / 16.0f;
        float edge = left ? 0.0f : 1.0f;
        float y = -0.00125f;
        float[][] points = new float[][]{{0.0f, y, -0.05f, 0.5f, 0.0f}, {outer, y, -0.05f, edge, 0.0f}, {outer, y, 0.065625f, edge, 1.0f}, {0.0f, y, 0.065625f, 0.5f, 1.0f}};
        VertexConsumer vc = MC.renderBuffers().bufferSource().getBuffer(RenderType.entityCutoutNoCull((ResourceLocation)InkClient.tex("butterfly-" + (white ? "white" : "black"))));
        for (int k = 0; k < 4; ++k) {
            float[] p = points[k];
            vc.vertex(ps.last().pose(), p[0], p[1], p[2]).color(1.0f, 1.0f, 1.0f, 1.0f).uv(p[3], p[4]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(ps.last().normal(), 0.0f, -1.0f, 0.0f).endVertex();
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void arm(PoseStack ps, int side, int light) {
        if (InkClient.MC.player == null) {
            return;
        }
        PlayerRenderer renderer = (PlayerRenderer)MC.getEntityRenderDispatcher().getRenderer(InkClient.MC.player);
        ModelPart arm = side == 0 ? ((PlayerModel)renderer.getModel()).leftArm : ((PlayerModel)renderer.getModel()).rightArm;
        ModelPart sleeve = side == 0 ? ((PlayerModel)renderer.getModel()).leftSleeve : ((PlayerModel)renderer.getModel()).rightSleeve;
        PartPose ap = arm.storePose();
        PartPose sp = sleeve.storePose();
        boolean av = arm.visible;
        boolean sv = sleeve.visible;
        ps.pushPose();
        ps.translate((side == 0 ? 4.75 : -4.75) / 16.0, -0.57291666666875, 0.0);
        ps.scale(0.75f, 1.4166666f, 1.0f);
        boolean slim = "slim".equals(InkClient.MC.player.getModelName());
        float nativeCenterX = (side == 0 ? 1 : -1) * (slim ? 1 : 2);
        ps.translate(nativeCenterX / 16.0f, 0.5f, 0.0f);
        ps.mulPose(Axis.ZP.rotationDegrees(180.0f));
        try {
            arm.setPos(0.0f, 0.0f, 0.0f);
            arm.setRotation(0.0f, 0.0f, 0.0f);
            sleeve.copyFrom(arm);
            arm.visible = true;
            sleeve.visible = InkClient.MC.player.isModelPartShown(side == 0 ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE);
            VertexConsumer vc = MC.renderBuffers().bufferSource().getBuffer(RenderType.entityTranslucent((ResourceLocation)InkClient.MC.player.getSkinTextureLocation()));
            arm.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
            sleeve.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
        }
        finally {
            ps.popPose();
            arm.loadPose(ap);
            sleeve.loadPose(sp);
            arm.visible = av;
            sleeve.visible = sv;
        }
    }

    static void muzzle(PoseStack ps, int side, double age) {
        double dt;
        if (age < 0.0 || age > 0.36) {
            return;
        }
        if (age < 0.05) {
            float scale = 0.24f * (float)Math.min(1.0, age / 0.025);
            ps.pushPose();
            ps.scale(scale, scale, scale);
            ps.mulPose(Axis.ZP.rotationDegrees((float)((FIRED[side] * 391.7 + (double)(side * 71)) % 360.0)));
            ps.translate(0.0f, -1.0f, 0.0f);
            MultiBufferSource.BufferSource source = MC.renderBuffers().bufferSource();
            RenderType type = RenderType.entityTranslucent((ResourceLocation)InkClient.tex("native-flash-" + (side == 1 ? "white" : "black")));
            NATIVE_FLASH.renderToBuffer(ps, source.getBuffer(type), 0xF000F0, OverlayTexture.NO_OVERLAY, 1.0f, 1.0f, 1.0f, 1.0f);
            ps.popPose();
        }
        if ((dt = age - 0.012) < 0.0) {
            return;
        }
        float u = (float)Math.min(1.0, dt / 0.32);
        float fade = 1.0f - InkClient.smooth(0.12f, 0.32f, (float)dt);
        float radius = 0.018f + 0.34f * (1.0f - (float)Math.exp(-dt * 17.0));
        int stage = Math.min(5, (int)(u * 6.0f));
        ps.pushPose();
        ps.translate(0.0, 0.0, -(0.006 + 0.055 * (1.0 - Math.exp(-dt * 11.0))));
        ps.mulPose(Axis.ZP.rotationDegrees((float)((FIRED[side] * 93.0 + (double)(side * 17)) % 360.0)));
        float r = radius / 0.6269531f;
        InkClient.quad(ps, InkClient.tex("shock-" + (side == 1 ? "white" : "black") + "-" + stage), -r, -r, r, r, 0.0f, 1.0f, 1.0f, 0.0f, fade, 1.0f, 1.0f, 1.0f);
        ps.popPose();
    }

    public static void receive(InkMod.Packet p) {
        if (InkClient.MC.level == null) {
            return;
        }
        double now = InkClient.time();
        if (p.kind() == 0) {
            int side;
            InkThirdPerson.serverShot(p.owner(), p.white());
            if (FLIGHTS.size() >= 16) {
                FLIGHTS.remove(FLIGHTS.keySet().iterator().next());
            }
            int n = side = p.white() ? 1 : 0;
            if (InkClient.MC.player != null && p.owner() == InkClient.MC.player.getId() && MUZZLE_VIEW[side] != null) {
                while (ORIGINS.size() >= 64) {
                    ORIGINS.remove(ORIGINS.keySet().iterator().next());
                }
                ORIGINS.put(p.id(), new Origin(new Vector3f((Vector3fc)MUZZLE_VIEW[side]), InkClient.MC.gameRenderer.getMainCamera().getXRot(), InkClient.MC.gameRenderer.getMainCamera().getYRot(), now, p.white()));
            }
            Vec3 start = p.pos();
            if (InkClient.MC.player != null && p.owner() == InkClient.MC.player.getId() && MUZZLE_VIEW[side] != null) {
                Vector3f v = new Vector3f((Vector3fc)MUZZLE_VIEW[side]);
                Camera cam = InkClient.MC.gameRenderer.getMainCamera();
                v.rotate((Quaternionfc)cam.rotation());
                start = cam.getPosition().add((double)v.x, (double)v.y, (double)v.z);
            }
            FLIGHTS.put(p.id(), new Flight(start, p.white(), now, p.id()));
            return;
        }
        Flight f = FLIGHTS.get(p.id());
        if (f != null && (p.kind() == 1 || p.kind() == 2 || p.kind() == 3)) {
            f.prev = f.pos;
            f.pos = p.pos();
            f.last = now;
            if (f.path.size() < 24) {
                f.path.add(p.pos());
            }
        }
        if (p.kind() == 2 || p.kind() == 3) {
            if (HITS.size() >= 16) {
                HITS.removeFirst();
            }
            int active = HITS.stream().mapToInt(h -> now - h.born < 0.72 ? h.count : 0).sum();
            int count = Math.min(7 - active, p.kind() == 2 ? 3 : 2);
            HITS.addLast(new Hit(p.pos(), p.normal(), p.white(), p.kind() == 2, now, p.id(), Math.max(0, count)));
            InkMod.LOG.info("[Ink] client received confirmed {} impact id={}", (Object)(p.kind() == 2 ? "entity" : "block"), (Object)p.id());
            if (f != null) {
                f.done = true;
            }
        } else if (p.kind() == 4 && f != null) {
            f.done = true;
        }
    }

    private static void addWing(Wing w) {
        while (WINGS.size() >= 72) {
            WINGS.removeFirst();
        }
        WINGS.addLast(w);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        double t = InkClient.time();
        FLIGHTS.values().removeIf(f -> t - f.born > 0.38 || t - f.last > 1.5);
        ORIGINS.values().removeIf(o -> t - o.born > 1.5);
        InkClient.applyOrigins();
        WINGS.removeIf(w -> t - w.born > w.life);
        HITS.removeIf(h -> t - h.born > 1.12);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) {
            FLIGHTS.clear();
            ORIGINS.clear();
            WINGS.clear();
            HITS.clear();
            InkClient.FIRED[1] = -100.0;
            InkClient.FIRED[0] = -100.0;
            InkClient.MUZZLE_VIEW[1] = null;
            InkClient.MUZZLE_VIEW[0] = null;
            nextWhite = false;
            InkThirdPerson.clear();
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (InkClient.MC.level == null) {
            return;
        }
        InkClient.applyOrigins();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        double now = InkClient.time();
        PoseStack ps = e.getPoseStack();
        Vec3 camera = e.getCamera().getPosition();
        ps.pushPose();
        ps.translate(-camera.x, -camera.y, -camera.z);
        for (Flight f : FLIGHTS.values()) {
            float u = (float)((now - f.born) / 0.3);
            if (u < 0.0f || u > 1.0f || f.path.size() < 2) continue;
            for (int j = 0; j < (f.seed % 3 == 0 ? 2 : 1); ++j) {
                float v = u - (float)j * 0.1f;
                if (v < 0.0f || v > 1.0f) continue;
                Vec3 pt = InkClient.path(f, 1.0 - Math.pow(1.0f - v, 1.55));
                Vec3 dir = f.pos.subtract(f.path.get(0)).normalize();
                Vec3 cross = dir.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
                double bend = Math.sin((double)v * Math.PI) * Math.sin((double)v * 3.8 + 0.35) * (j == 0 ? 0.32 : -0.18);
                pt = pt.add(cross.scale(bend)).add(0.0, Math.sin((double)v * Math.PI) * 0.12, 0.0);
                float wing = 0.13f + InkClient.smooth(0.06f, 0.22f, v) * (1.0f - InkClient.smooth(0.73f, 0.97f, v)) * (0.45f + 0.42f * (float)Math.pow(Math.sin((double)v * 8.5 + (double)j * 0.8), 2.0));
                InkClient.butterflyShape(ps, pt, j == 1 && f.seed % 2 == 0 ? !f.white : f.white, j == 0 ? 0.32f : 0.2f, InkClient.smooth(0.0f, 0.07f, v) * (1.0f - InkClient.smooth(0.62f, 1.0f, v)), now, f.seed + j, wing);
            }
        }
        for (Hit h : HITS) {
            Vec3 p;
            float age = (float)(now - h.born);
            if (age < 0.0f || (double)age > 0.78) continue;
            Vec3 normal = h.normal.lengthSqr() < 0.001 ? new Vec3(0.0, 1.0, 0.0) : h.normal;
            Vec3 right = normal.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
            if (right.lengthSqr() < 0.01) {
                right = new Vec3(1.0, 0.0, 0.0);
            }
            Vec3 up = right.cross(normal).normalize();
            if ((double)age < 0.29) {
                float fade = 1.0f - InkClient.smooth(0.075f, 0.29f, age);
                float radius = 0.1f + 0.64f * (1.0f - (float)Math.exp(-age * 24.0f));
                for (int j = 0; j < 27; ++j) {
                    double theta = (double)j * 2.399963 + (double)h.seed;
                    double rr = (double)radius * (0.6 + (double)InkClient.random(j, h.seed) * 0.6);
                    p = h.pos.add(right.scale(Math.cos(theta) * rr)).add(up.scale(Math.sin(theta) * rr));
                    InkClient.shard(ps, p, h.white, 0.12f + InkClient.random(j, 2.0) * 0.17f, fade, theta);
                }
            }
            for (int j = 0; j < h.count; ++j) {
                boolean color = (j == 2) ? !h.white : h.white;
                float life;
                float dt = age - 0.025f - (float)j * 0.058f;
                float f = life = j == 0 ? 0.36f : 0.63f;
                if (dt < 0.0f || dt > life) continue;
                double angle = -2.95 + (double)j * 1.32 + (double)InkClient.random(h.seed, j) * 0.35;
                double travel = (1.0 - Math.exp(-dt * 4.0f)) / 4.0 * (j == 0 ? 5.6 : 4.1);
                p = h.pos.add(right.scale(Math.cos(angle) * travel)).add(up.scale(Math.sin(angle) * travel)).add(normal.scale(0.08 + travel * 0.25)).add(0.0, Math.pow(Math.max(0.0, (double)dt - 0.1), 2.0) * 1.5, 0.0);
                float morph = InkClient.smooth(0.026f, 0.115f, dt);
                float alpha = 1.0f - InkClient.smooth(life - 0.16f, life, dt);
                if (morph < 1.0f) {
                    InkClient.shard(ps, p, color, 0.22f, alpha * (1.0f - morph), angle);
                }
                float open = InkClient.smooth(0.03f, 0.14f, dt) * (1.0f - InkClient.smooth(life - 0.13f, life, dt));
                float wing = 0.075f + open * (0.12f + 0.88f * (float)Math.pow(Math.sin(dt * 16.0f + (float)j), 2.0));
                InkClient.butterflyShape(ps, p, color, j == 0 ? 0.38f : 0.3f, alpha * morph, now, h.seed + j, wing);
            }
        }
        ps.popPose();
        MC.renderBuffers().bufferSource().endBatch();
    }

    private static void applyOrigins() {
        if (InkClient.MC.level == null || InkClient.MC.player == null) {
            return;
        }
        for (Map.Entry<Integer, Origin> entry : ORIGINS.entrySet()) {
            EntityKineticBullet bullet;
            Entity entity;
            Origin o = entry.getValue();
            if (o.applied || !((entity = InkClient.MC.level.getEntity(entry.getKey().intValue())) instanceof EntityKineticBullet) || !InkMod.GUN.equals((Object)(bullet = (EntityKineticBullet)entity).getGunId()) || bullet.getOwner() != InkClient.MC.player) continue;
            bullet.setFirstPersonRenderOffset(new Vector3f((Vector3fc)o.offset));
            bullet.setCameraXRot(o.pitch);
            bullet.setCameraYRot(o.yaw);
            o.applied = true;
            InkMod.LOG.info("[Ink] native tracer anchor id={} side={} offset={}", new Object[]{entry.getKey(), o.white ? "white" : "black", o.offset});
        }
    }

    private static Vec3 path(Flight f, double u) {
        double total = 0.0;
        for (int i = 1; i < f.path.size(); ++i) {
            total += f.path.get(i).distanceTo(f.path.get(i - 1));
        }
        double target = total * Math.max(0.0, Math.min(1.0, u));
        for (int i = 1; i < f.path.size(); ++i) {
            Vec3 b;
            Vec3 a = f.path.get(i - 1);
            double d = a.distanceTo(b = f.path.get(i));
            if (target <= d) {
                return a.lerp(b, d < 1.0E-8 ? 0.0 : target / d);
            }
            target -= d;
        }
        return f.pos;
    }

    private static void shard(PoseStack ps, Vec3 p, boolean white, float size, float a, double angle) {
        if (a <= 0.0f) {
            return;
        }
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(InkClient.MC.gameRenderer.getMainCamera().rotation());
        ps.mulPose(Axis.ZP.rotation((float)angle));
        InkClient.triangle(ps, -size / 2.0f, 0.0f, size * 0.18f, -size * 0.12f, size / 2.0f, 0.0f, a, white);
        InkClient.triangle(ps, -size / 2.0f, 0.0f, size * 0.1f, size * 0.07f, size / 2.0f, 0.0f, a, white);
        ps.popPose();
    }

    private static void triangle(PoseStack ps, float ax, float ay, float bx, float by, float cx, float cy, float a, boolean white) {
        VertexConsumer vc = MC.renderBuffers().bufferSource().getBuffer(RenderType.entityTranslucent((ResourceLocation)InkClient.tex("solid")));
        float col = white ? 0.95f : 0.025f;
        float[][] pts = new float[][]{{ax, ay}, {bx, by}, {cx, cy}, {cx, cy}};
        for (int k = 0; k < 8; ++k) {
            float[] v = pts[k < 4 ? k : 7 - k];
            vc.vertex(ps.last().pose(), v[0], v[1], 0.0f).color(col, col, col, a).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(ps.last().normal(), 0.0f, 0.0f, 1.0f).endVertex();
        }
    }

    private static void butterflyShape(PoseStack ps, Vec3 p, boolean white, float span, float alpha, double t, double seed, float wing) {
        if ((double)alpha <= 0.005) {
            return;
        }
        ps.pushPose();
        ps.translate(p.x, p.y, p.z);
        ps.mulPose(InkClient.MC.gameRenderer.getMainCamera().rotation());
        ps.mulPose(Axis.ZP.rotation((float)(Math.sin(t * 6.0 + seed) * 0.22)));
        float flap = (float)Math.acos(Math.max(0.055, (double)Math.min(1.0f, wing)));
        float height = span;
        ResourceLocation texture = InkClient.tex("butterfly-" + (white ? "white" : "black"));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotation(flap));
        InkClient.quad(ps, texture, -span / 2.0f, -height / 2.0f, 0.0f, height / 2.0f, 0.0f, 1.0f, 0.5f, 0.0f, alpha, 1.0f, 1.0f, 1.0f);
        ps.popPose();
        ps.pushPose();
        ps.mulPose(Axis.YP.rotation(-flap));
        InkClient.quad(ps, texture, 0.0f, -height / 2.0f, span / 2.0f, height / 2.0f, 0.5f, 1.0f, 1.0f, 0.0f, alpha, 1.0f, 1.0f, 1.0f);
        ps.popPose();
        ps.popPose();
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0.0f, Math.min(1.0f, (x - a) / (b - a)));
        return t * t * (3.0f - 2.0f * t);
    }

    private static float random(double a, double b) {
        double r = Math.sin(a * 12.9898 + b * 78.233) * 43758.5453;
        return (float)(r - Math.floor(r));
    }

    private static void quad(PoseStack ps, ResourceLocation tex, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float a, float r, float g, float b) {
        VertexConsumer vc = MC.renderBuffers().bufferSource().getBuffer(RenderType.entityTranslucent((ResourceLocation)tex));
        float[][] verts = new float[][]{{x0, y0, u0, v0}, {x1, y0, u1, v0}, {x1, y1, u1, v1}, {x0, y1, u0, v1}};
        for (int k = 0; k < 8; ++k) {
            float[] v = verts[k < 4 ? k : 7 - k];
            vc.vertex(ps.last().pose(), v[0], v[1], 0.0f).color(r, g, b, Math.max(0.0f, Math.min(1.0f, a))).uv(v[2], v[3]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(ps.last().normal(), 0.0f, 0.0f, k < 4 ? 1.0f : -1.0f).endVertex();
        }
    }

    private static class Origin {
        final Vector3f offset;
        final float pitch;
        final float yaw;
        final double born;
        final boolean white;
        boolean applied = false;

        Origin(Vector3f v, float p, float y, double t, boolean w) {
            this.offset = v;
            this.pitch = p;
            this.yaw = y;
            this.born = t;
            this.white = w;
        }
    }

    private static class Flight {
        Vec3 pos;
        Vec3 prev;
        final boolean white;
        final double born;
        final int seed;
        double last;
        boolean done;
        final List<Vec3> path = new ArrayList<Vec3>();

        Flight(Vec3 p, boolean w, double t, int id) {
            this.pos = this.prev = p;
            this.white = w;
            this.born = this.last = t;
            this.seed = id;
            this.path.add(p);
        }
    }

    private record Hit(Vec3 pos, Vec3 normal, boolean white, boolean entity, double born, int seed, int count) {
    }

    private record Wing(Vec3 pos, boolean white, double born, double life, double size, Vec3 dir, double seed) {
    }
}

