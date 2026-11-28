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
import com.tacz.guns.api.client.other.IThirdPersonAnimation;
import com.tacz.guns.api.event.common.GunDrawEvent;
import com.tacz.guns.api.event.common.GunFireSelectEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.model.bedrock.BedrockModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.resource.ClientAssetsManager;
import com.tacz.guns.client.resource.pojo.model.BedrockModelPOJO;
import com.tacz.guns.client.resource.pojo.model.BedrockVersion;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;


import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT)
public class InkThirdPerson {
    private static final Map<Integer, State> STATES = new HashMap<Integer, State>();
    private static final BedrockModel[] MODELS = new BedrockModel[2];
    private static final Minecraft MC = Minecraft.getInstance();

    private static double time() {
        return (double)System.nanoTime() * 1.0E-9;
    }

    private static State state(int id) {
        if (STATES.size() > 128) {
            STATES.clear();
        }
        return STATES.computeIfAbsent(id, k -> new State());
    }

    static void clear() {
        STATES.clear();
    }

    static void shot(int id, boolean white) {
        State s = InkThirdPerson.state(id);
        s.fired[white ? 1 : 0] = InkThirdPerson.time();
        s.nextWhite = !white;
    }

    static void serverShot(int id, boolean white) {
        if (InkThirdPerson.MC.player == null || id != InkThirdPerson.MC.player.getId()) {
            InkThirdPerson.shot(id, white);
        }
    }

    @SubscribeEvent
    public static void draw(GunDrawEvent e) {
        if (e.getLogicalSide().isClient() && InkMod.isGun(e.getCurrentGunItem())) {
            State s = InkThirdPerson.state(e.getEntity().getId());
            s.nextWhite = false;
        }
    }

    @SubscribeEvent
    public static void mode(GunFireSelectEvent e) {
        if (e.getLogicalSide().isClient() && InkMod.isGun(e.getGunItemStack())) {
            InkThirdPerson.state((int)e.getShooter().getId()).nextWhite = false;
        }
    }

    private static boolean active(LivingEntity e) {
        return InkMod.isGun(e.getMainHandItem()) && e.getPose() != Pose.SLEEPING && e.getPose() != Pose.FALL_FLYING && !e.isSwimming() && !e.onClimbable();
    }

    private static void pose(LivingEntity e, ModelPart r, ModelPart l, ModelPart body, ModelPart head, float aim) {
        if (!InkThirdPerson.active(e)) {
            return;
        }
        boolean auto = "AUTO".equals(IGun.getIGunOrNull((ItemStack)e.getMainHandItem()).getFireMode(e.getMainHandItem()).name());
        boolean white = InkThirdPerson.state((int)e.getId()).nextWhite;
        for (int i = 0; i < 2; ++i) {
            float sign;
            ModelPart a = i == 0 ? l : r;
            float f = sign = i == 0 ? 1.0f : -1.0f;
            boolean ready = auto || (i == 1 ? white : !white);
            a.xRot = ready ? -1.43f + head.xRot : 0.1f;
            a.yRot = ready ? head.yRot + sign * 0.08f : 0.0f;
            a.zRot = sign * (ready ? 0.055f : 0.12f);
            a.x = i == 0 ? 5.0f : -5.0f;
            a.z = 0.0f;
        }
    }

    private static BedrockModel model(int side) {
        if (MODELS[side] != null) {
            return MODELS[side];
        }
        try (InputStreamReader reader = new InputStreamReader(MC.getResourceManager().open(new ResourceLocation("shengxuan", "models/third_" + (side == 0 ? "black" : "white") + ".json")), StandardCharsets.UTF_8);){
            InkThirdPerson.MODELS[side] = new BedrockModel((BedrockModelPOJO)ClientAssetsManager.GSON.fromJson((Reader)reader, BedrockModelPOJO.class), BedrockVersion.NEW);
        }
        catch (Exception ex) {
            InkMod.LOG.error("Unable to load dual third-person mesh", (Throwable)ex);
        }
        return MODELS[side];
    }

    private static class State {
        double[] fired = new double[]{-100.0, -100.0};
        boolean nextWhite;

        private State() {
        }
    }

    private static class DualLayer
    extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        DualLayer(PlayerRenderer parent) {
            super((RenderLayerParent)parent);
        }

        public void render(PoseStack ps, MultiBufferSource source, int light, AbstractClientPlayer e, float limb, float speed, float partial, float age, float yaw, float pitch) {
            if (!InkMod.isGun(e.getMainHandItem()) || e.isInvisible()) {
                return;
            }
            State s = InkThirdPerson.state(e.getId());
            double now = InkThirdPerson.time();
            for (int i = 0; i < 2; ++i) {
                BedrockModel m = InkThirdPerson.model(i);
                if (m == null) continue;
                ModelPart arm = i == 0 ? ((PlayerModel)this.getParentModel()).leftArm : ((PlayerModel)this.getParentModel()).rightArm;
                boolean slim = "slim".equals(e.getModelName());
                ps.pushPose();
                arm.translateAndRotate(ps);
                ps.translate((double)(i == 0 ? 1 : -1) * (slim ? 0.5 : 1.0) / 16.0, 0.5625, 0.0);
                ps.mulPose(Axis.XP.rotationDegrees(90.0f));
                ps.scale(0.68f, 0.68f, 0.68f);
                double dt = now - s.fired[i];
                RenderType type = RenderType.entityCutout((ResourceLocation)new ResourceLocation("shengxuan", "textures/gun/dual.png"));
                VertexConsumer buffer = source.getBuffer(type);
                for (BedrockPart root : m.getShouldRender()) {
                    root.render(ps, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, buffer, light, OverlayTexture.NO_OVERLAY);
                }
                if (dt >= 0.0 && dt < 0.36) {
                    ps.pushPose();
                    ps.translate(0.0, -0.23222875000000004, -0.818861875);
                    InkClient.muzzle(ps, i, dt);
                    ps.popPose();
                }
                ps.popPose();
            }
        }
    }

    @Mod.EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> TimelessAPI.registerThirdPersonAnimation("limbus_ink_dual", (IThirdPersonAnimation)new IThirdPersonAnimation(){

                public void animateGunHold(LivingEntity e, ModelPart r, ModelPart l, ModelPart b, ModelPart h) {
                    InkThirdPerson.pose(e, r, l, b, h, 0.0f);
                }

                public void animateGunAim(LivingEntity e, ModelPart r, ModelPart l, ModelPart b, ModelPart h, float aim) {
                    InkThirdPerson.pose(e, r, l, b, h, aim);
                }
            }));
        }

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (String skin : e.getSkins()) {
                PlayerRenderer r = (PlayerRenderer)e.getSkin(skin);
                if (r == null) continue;
                r.addLayer((RenderLayer)new DualLayer(r));
            }
        }

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent e) {
            e.registerReloadListener((PreparableReloadListener)((ResourceManagerReloadListener)manager -> {
                InkThirdPerson.MODELS[1] = null;
                InkThirdPerson.MODELS[0] = null;
            }));
        }
    }
}

