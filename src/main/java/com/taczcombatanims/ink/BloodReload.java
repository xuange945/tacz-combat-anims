package com.taczcombatanims.ink;

/*
 * Ported from the "Shengxuan" E.G.O addon (original author: wula) into TaCZ Combat Animations.
 * Twin ink pistols: alternating white/black shots, ink butterfly trails, ink impact bursts,
 * first-person muzzle flash + shock rings, third-person dual-mesh hands, and a blood reload
 * (every reload costs 2 HP).
 */

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.item.IGun;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class BloodReload {
    private static final float COST = 2.0f;
    private final Map<UUID, Pending> pending = new HashMap<UUID, Pending>();

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void begin(GunReloadEvent event) {
        if (!InkMod.isGun(event.getGunItemStack())) {
            return;
        }
        LivingEntity livingEntity = event.getEntity();
        if (!(livingEntity instanceof Player)) {
            return;
        }
        Player player = (Player)livingEntity;
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        if (player.getHealth() <= 2.0f) {
            event.setCanceled(true);
            if (event.getLogicalSide().isServer()) {
                player.displayClientMessage((Component)Component.literal((String)"\u751f\u547d\u503c\u987b\u8d85\u8fc71\u9897\u5fc3\u624d\u80fd\u6362\u5f39"), true);
            }
            return;
        }
        if (!event.getLogicalSide().isServer() || !(player instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer sp = (ServerPlayer)player;
        ItemStack stack = event.getGunItemStack();
        IGun gun = IGun.getIGunOrNull((ItemStack)stack);
        this.pending.put(sp.getUUID(), new Pending(stack, gun.getCurrentAmmoCount(stack), gun.hasBulletInBarrel(stack)));
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        Player player;
        if (event.phase != TickEvent.Phase.END || !((player = event.player) instanceof ServerPlayer)) {
            return;
        }
        ServerPlayer player2 = (ServerPlayer)player;
        Pending p = this.pending.get(player2.getUUID());
        if (p == null) {
            return;
        }
        if (!player2.isAlive() || player2.getMainHandItem() != p.stack || player2.isSpectator()) {
            this.pending.remove(player2.getUUID());
            return;
        }
        IGun gun = IGun.getIGunOrNull((ItemStack)p.stack);
        if (gun == null || !InkMod.isGun(p.stack)) {
            this.pending.remove(player2.getUUID());
            return;
        }
        int ammo = gun.getCurrentAmmoCount(p.stack);
        if (ammo > p.ammo) {
            this.pending.remove(player2.getUUID());
            if (player2.isCreative()) {
                return;
            }
            if (player2.getHealth() <= 2.0f) {
                gun.setCurrentAmmoCount(p.stack, p.ammo);
                gun.setBulletInBarrel(p.stack, p.barrel);
                IGunOperator.fromLivingEntity((LivingEntity)player2).cancelReload();
                player2.displayClientMessage((Component)Component.literal((String)"\u751f\u547d\u503c\u4e0d\u8db3\uff0c\u6362\u5f39\u53d6\u6d88"), true);
                InkMod.LOG.info("[BloodReload] rejected at feed; ammo restored to {}", (Object)p.ammo);
                return;
            }
            float before = player2.getHealth();
            player2.setHealth(before - 2.0f);
            InkMod.LOG.info("[BloodReload] paid uuid={} ammo={}->{} health={}->{}", new Object[]{player2.getUUID(), p.ammo, ammo, Float.valueOf(before), Float.valueOf(player2.getHealth())});
            return;
        }
        boolean reloading = IGunOperator.fromLivingEntity((LivingEntity)player2).getSynReloadState().getStateType().isReloading();
        if (++p.ticks > 200 || !reloading && p.ticks > 2) {
            this.pending.remove(player2.getUUID());
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        this.pending.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void stop(ServerStoppedEvent event) {
        this.pending.clear();
    }

    private static final class Pending {
        final ItemStack stack;
        final int ammo;
        final boolean barrel;
        int ticks;

        Pending(ItemStack stack, int ammo, boolean barrel) {
            this.stack = stack;
            this.ammo = ammo;
            this.barrel = barrel;
        }
    }
}

