package com.taczcombatanims.ink;

/*
 * Ported from the "Shengxuan" E.G.O addon (original author: wula) into TaCZ Combat Animations.
 * Twin ink pistols: alternating white/black shots, ink butterfly trails, ink impact bursts,
 * first-person muzzle flash + shock rings, third-person dual-mesh hands, and a blood reload
 * (every reload costs 2 HP).
 */

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import com.tacz.guns.api.event.common.GunDrawEvent;
import com.tacz.guns.api.event.common.GunFireSelectEvent;
import com.tacz.guns.api.event.server.AmmoHitBlockEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.entity.EntityKineticBullet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;


import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;

public class InkMod {
    public static final String ID = TaCZCombatAnims.MOD_ID;
    public static final ResourceLocation GUN = new ResourceLocation("shengxuan", "dual");
    public static final Logger LOG = TaCZCombatAnims.LOGGER;
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel((ResourceLocation)new ResourceLocation(TaCZCombatAnims.MOD_ID, "ink_effects"), () -> "1", "1"::equals, "1"::equals);
    private static final Map<UUID, Flight> FLIGHTS = new HashMap<UUID, Flight>();
    private static final Map<UUID, Boolean> NEXT = new HashMap<UUID, Boolean>();

    public InkMod() {
    }

    /** 由 TaCZCombatAnims 的构造器调用：注册网络包与事件监听器 */
    public static void init() {
        CHANNEL.registerMessage(0, Packet.class, Packet::write, Packet::read, Packet::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        MinecraftForge.EVENT_BUS.register(new InkMod());
        MinecraftForge.EVENT_BUS.register(new BloodReload());
        LOG.info("[Ink] channel + handlers registered, gun={}", GUN);
    }

    /** 该子弹是否来自白色那一侧（圣宣左右手交替，服务端追踪）。查不到时按白枪处理。 */
    public static boolean isWhiteBullet(net.minecraft.world.entity.Entity bullet) {
        if (bullet == null) {
            return true;
        }
        Flight flight = FLIGHTS.get(bullet.getUUID());
        return flight == null || flight.white;
    }
    public static boolean isGun(ItemStack stack) {
        IGun g = IGun.getIGunOrNull((ItemStack)stack);
        return g != null && GUN.equals((Object)g.getGunId(stack));
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void draw(GunDrawEvent e) {
        if (e.getLogicalSide().isServer() && InkMod.isGun(e.getCurrentGunItem())) {
            NEXT.put(e.getEntity().getUUID(), false);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void mode(GunFireSelectEvent e) {
        if (e.getLogicalSide().isServer() && InkMod.isGun(e.getGunItemStack())) {
            NEXT.put(e.getShooter().getUUID(), false);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void join(EntityJoinLevelEvent e) {
        LivingEntity living;
        EntityKineticBullet b;
        Entity entity;
        if (e.getLevel().isClientSide() || !((entity = e.getEntity()) instanceof EntityKineticBullet) || !GUN.equals((Object)(b = (EntityKineticBullet)entity).getGunId())) {
            return;
        }
        Entity owner = b.getOwner();
        UUID key = owner == null ? b.getUUID() : owner.getUUID();
        boolean white = owner instanceof LivingEntity && IGunOperator.fromLivingEntity((LivingEntity)(living = (LivingEntity)owner)).getSynAimingProgress() > 0.9f ? true : NEXT.getOrDefault(key, false);
        NEXT.put(key, !white);
        Flight f = new Flight(b, white);
        FLIGHTS.put(b.getUUID(), f);
        InkMod.send(f, 0, b.position(), Vec3.ZERO);
        LOG.info("[Ink] real projectile spawn id={} side={} velocity={}", new Object[]{b.getId(), white ? "white" : "black", b.getDeltaMovement()});
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        Iterator<Flight> it = FLIGHTS.values().iterator();
        while (it.hasNext()) {
            Flight f = it.next();
            if (f.b.isRemoved() || f.b.tickCount > 80) {
                InkMod.send(f, 4, f.last, Vec3.ZERO);
                it.remove();
                continue;
            }
            f.last = f.b.position();
            InkMod.send(f, 1, f.last, Vec3.ZERO);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void block(AmmoHitBlockEvent e) {
        Flight f = FLIGHTS.get(e.getAmmo().getUUID());
        if (f == null) {
            return;
        }
        BlockHitResult r = e.getHitResult();
        this.hit(f, 3, r.getLocation().add(Vec3.atLowerCornerOf((Vec3i)r.getDirection().getNormal()).scale(0.015)), Vec3.atLowerCornerOf((Vec3i)r.getDirection().getNormal()), -1);
    }

    @SubscribeEvent
    public void hurt(EntityHurtByGunEvent.Post e) {
        if (e.getLogicalSide().isServer()) {
            this.entity(e.getBullet(), e.getHurtEntity());
        }
    }

    @SubscribeEvent
    public void kill(EntityKillByGunEvent e) {
        if (e.getLogicalSide().isServer()) {
            this.entity(e.getBullet(), (Entity)e.getKilledEntity());
        }
    }

    private void entity(Entity bullet, Entity target) {
        if (bullet == null || target == null) {
            return;
        }
        Flight f = FLIGHTS.get(bullet.getUUID());
        if (f == null) {
            return;
        }
        Vec3 start = bullet.position();
        Vec3 end = start.add(bullet.getDeltaMovement());
        Vec3 p = target.getBoundingBox().inflate(0.02).clip(start, end).orElse(target.getBoundingBox().getCenter());
        this.hit(f, 2, p, bullet.getDeltaMovement().normalize().scale(-1.0), target.getId());
    }

    private void hit(Flight f, int kind, Vec3 p, Vec3 normal, int target) {
        if (!f.hits.add(target)) {
            return;
        }
        f.last = p;
        InkMod.send(f, kind, p, normal);
        LOG.info("[Ink] confirmed {} hit id={} side={} at={}", new Object[]{kind == 2 ? "entity" : "block", f.b.getId(), f.white ? "white" : "black", p});
    }

    private static void send(Flight f, int kind, Vec3 pos, Vec3 normal) {
        Level level = f.b.level();
        if (!(level instanceof ServerLevel)) {
            return;
        }
        ServerLevel level2 = (ServerLevel)level;
        Vec3 center = kind == 0 ? f.b.position() : pos;
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(center.x, center.y, center.z, 96.0, level2.dimension())), (Object)new Packet(kind, f.b.getId(), f.b.getOwner() == null ? -1 : f.b.getOwner().getId(), f.white, pos, normal, level2.getGameTime()));
    }

    @SubscribeEvent
    public void unload(LevelEvent.Unload e) {
        if (!e.getLevel().isClientSide()) {
            FLIGHTS.values().removeIf(f -> f.b.level() == e.getLevel());
            NEXT.clear();
        }
    }

    public record Packet(int kind, int id, int owner, boolean white, Vec3 pos, Vec3 normal, long tick) {
        static void write(Packet p, FriendlyByteBuf b) {
            b.writeByte(p.kind);
            b.writeInt(p.id);
            b.writeInt(p.owner);
            b.writeBoolean(p.white);
            b.writeDouble(p.pos.x);
            b.writeDouble(p.pos.y);
            b.writeDouble(p.pos.z);
            b.writeFloat((float)p.normal.x);
            b.writeFloat((float)p.normal.y);
            b.writeFloat((float)p.normal.z);
            b.writeLong(p.tick);
        }

        static Packet read(FriendlyByteBuf b) {
            return new Packet(b.readUnsignedByte(), b.readInt(), b.readInt(), b.readBoolean(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), new Vec3((double)b.readFloat(), (double)b.readFloat(), (double)b.readFloat()), b.readLong());
        }

        static void handle(Packet p, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn((Dist)Dist.CLIENT, () -> () -> InkClient.receive(p)));
            ctx.get().setPacketHandled(true);
        }
    }

    private static class Flight {
        final EntityKineticBullet b;
        final boolean white;
        Vec3 last;
        final Set<Integer> hits = new HashSet<Integer>();

        Flight(EntityKineticBullet b, boolean w) {
            this.b = b;
            this.white = w;
            this.last = b.position();
        }
    }
}

