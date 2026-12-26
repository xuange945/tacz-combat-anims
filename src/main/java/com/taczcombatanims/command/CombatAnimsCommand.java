package com.taczcombatanims.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.DisplayShowOverride;
import com.taczcombatanims.combat.BulletEffectRegistry;
import com.taczcombatanims.combat.DamageColorRegistry;
import com.taczcombatanims.util.GunIds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * {@code /tacz_combat_anims reload|status|display}
 */
public final class CombatAnimsCommand {
    private static final String ROOT_NAME = "tacz_combat_anims";

    private CombatAnimsCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root =
                Commands.literal(ROOT_NAME).requires(source -> source.hasPermission(2));
        root.then(Commands.literal("reload").executes(CombatAnimsCommand::reload));
        root.then(Commands.literal("status").executes(CombatAnimsCommand::status));
        root.then(displayNoGun());
        root.then(displayWithGun());
        dispatcher.register(root);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> displayNoGun() {
        return Commands.literal("display")
                .executes(context -> displayShow(context, null))
                .then(Commands.literal("off").executes(context -> displayOff(context, null)))
                .then(poseChain());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> displayWithGun() {
        return Commands.literal("display")
                .then(Commands.argument("gun", ResourceLocationArgument.id())
                        .executes(context -> displayShow(context, gunArg(context)))
                        .then(Commands.literal("off").executes(context -> displayOff(context, gunArg(context))))
                        .then(poseChain()));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Float> poseChain() {
        RequiredArgumentBuilder<CommandSourceStack, Float> roll =
                Commands.argument("roll", FloatArgumentType.floatArg())
                        .executes(context -> displaySet(context, gunArg(context), 0.5F))
                        .then(Commands.argument("scale", FloatArgumentType.floatArg())
                                .executes(context -> displaySet(context, gunArg(context), scaleArg(context))));
        RequiredArgumentBuilder<CommandSourceStack, Float> yaw =
                Commands.argument("yaw", FloatArgumentType.floatArg()).then(roll);
        RequiredArgumentBuilder<CommandSourceStack, Float> pitch =
                Commands.argument("pitch", FloatArgumentType.floatArg()).then(yaw);
        RequiredArgumentBuilder<CommandSourceStack, Float> z =
                Commands.argument("z", FloatArgumentType.floatArg()).then(pitch);
        RequiredArgumentBuilder<CommandSourceStack, Float> y =
                Commands.argument("y", FloatArgumentType.floatArg()).then(z);
        return Commands.argument("x", FloatArgumentType.floatArg()).then(y);
    }

    @Nullable
    private static ResourceLocation gunArg(CommandContext<CommandSourceStack> context) {
        try {
            return ResourceLocationArgument.getId(context, "gun");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static float scaleArg(CommandContext<CommandSourceStack> context) {
        try {
            return FloatArgumentType.getFloat(context, "scale");
        } catch (IllegalArgumentException e) {
            return 0.5F;
        }
    }

    @Nullable
    private static ResourceLocation resolveGun(@Nullable ResourceLocation explicit) {
        if (explicit != null) {
            return explicit;
        }
        return DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> () -> {
            LocalPlayer player = Minecraft.getInstance().player;
            return player == null ? null : GunIds.gunIdOf(player.getMainHandItem());
        });
    }

    private static int displayShow(CommandContext<CommandSourceStack> context, @Nullable ResourceLocation explicit) {
        CommandSourceStack source = context.getSource();
        ResourceLocation gunId = resolveGun(explicit);
        if (gunId == null) {
            source.sendFailure(Component.literal(
                    "手上没有枪械。请手持目标枪，或用 /tacz_combat_anims display <枪械ID> <x> <y> <z> <pitch> <yaw> <roll> 指定"));
            return 0;
        }
        DisplayShowOverride.setActive(gunId);
        DisplayShowOverride.Pose pose = DisplayShowOverride.get(gunId);
        source.sendSystemMessage(Component.literal("===== 热栏展示位姿 · " + gunId + " =====").withStyle(ChatFormatting.GOLD));
        if (pose == null) {
            source.sendSystemMessage(Component.literal("当前: 未设置（使用枪包原始配置）").withStyle(ChatFormatting.GRAY));
        } else {
            source.sendSystemMessage(Component.literal("当前: " + pose.describe()).withStyle(ChatFormatting.GREEN));
            source.sendSystemMessage(Component.literal("可直接写入枪包 display 配置的片段：").withStyle(ChatFormatting.YELLOW));
            for (String line : DisplayShowOverride.toConfigSnippet(gunId, 0).split("\n")) {
                source.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.WHITE));
            }
        }
        source.sendSystemMessage(Component.literal(
                "用法: /tacz_combat_anims display [枪械ID] <x> <y> <z> <pitch> <yaw> <roll> [scale]").withStyle(ChatFormatting.YELLOW));
        source.sendSystemMessage(Component.literal("  x  左右（负 = 玩家右侧）").withStyle(ChatFormatting.GRAY));
        source.sendSystemMessage(Component.literal("  y  上下（24 ≈ 肩高，12 ≈ 腰高）").withStyle(ChatFormatting.GRAY));
        source.sendSystemMessage(Component.literal("  z  前后（正 = 朝前）").withStyle(ChatFormatting.GRAY));
        source.sendSystemMessage(Component.literal("  旋转顺序 z(roll) → y(yaw) → x(pitch)；pitch≈±90° 会万向锁").withStyle(ChatFormatting.GRAY));
        if (DisplayShowOverride.size() > 0) {
            source.sendSystemMessage(Component.literal("已设置覆盖的枪: " + DisplayShowOverride.view().keySet()).withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private static int displayOff(CommandContext<CommandSourceStack> context, @Nullable ResourceLocation explicit) {
        ResourceLocation gunId = resolveGun(explicit);
        CommandSourceStack source = context.getSource();
        if (gunId == null) {
            DisplayShowOverride.clearAll();
            source.sendSystemMessage(Component.literal("已清除全部热栏展示位姿覆盖").withStyle(ChatFormatting.GREEN));
            return 1;
        }
        DisplayShowOverride.clear(gunId);
        source.sendSystemMessage(Component.literal("已清除 " + gunId + " 的覆盖值，回到枪包配置").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private static int displaySet(CommandContext<CommandSourceStack> context, @Nullable ResourceLocation explicit, float scale) {
        CommandSourceStack source = context.getSource();
        ResourceLocation gunId = resolveGun(explicit);
        if (gunId == null) {
            source.sendFailure(Component.literal("手上没有枪械，无法确定目标。请显式指定枪械 ID。"));
            return 0;
        }
        float x = FloatArgumentType.getFloat(context, "x");
        float y = FloatArgumentType.getFloat(context, "y");
        float z = FloatArgumentType.getFloat(context, "z");
        float pitch = FloatArgumentType.getFloat(context, "pitch");
        float yaw = FloatArgumentType.getFloat(context, "yaw");
        float roll = FloatArgumentType.getFloat(context, "roll");
        DisplayShowOverride.set(gunId, new DisplayShowOverride.Pose(x, y, z, pitch, yaw, roll, scale, scale, scale));
        source.sendSystemMessage(Component.literal("已更新 " + gunId + " → " + DisplayShowOverride.get(gunId).describe())
                .withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        long startedAt = System.nanoTime();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Minecraft.getInstance().execute(() -> {
            try {
                ResourceManager manager = Minecraft.getInstance().getResourceManager();
                DamageColorRegistry.reload(manager, null);
                BulletEffectRegistry.reload(manager, null);
                TaCZCombatAnims.LOGGER.info("[TaCZ Combat Anims] reloaded on the client thread: {} effects",
                        BulletEffectRegistry.size());
            } catch (Exception e) {
                TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] client reload failed", e);
            }
        }));
        double ms = (System.nanoTime() - startedAt) / 1_000_000.0;
        CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal(String.format("[TaCZ Combat Anims] 重载完成，耗时 %.2f ms", ms))
                .withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal("===== TaCZ Combat Anims 状态 =====").withStyle(ChatFormatting.GOLD));
        source.sendSystemMessage(Component.literal("特效子弹条目: " + BulletEffectRegistry.size()));
        source.sendSystemMessage(Component.literal("伤害颜色条目: " + DamageColorRegistry.size()));
        return 1;
    }
}
