package com.taczcombatanims.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.client.DisplayShowOverride;
import com.taczcombatanims.data.CombatAnimData;
import com.taczcombatanims.data.CombatAnimRegistry;
import java.util.Map.Entry;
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
            return player == null ? null : CombatAnimRegistry.gunIdOf(player.getMainHandItem());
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
                CombatAnimRegistry.reload(manager, null);
            com.taczcombatanims.combat.DamageColorRegistry.reload(manager, null);
                com.taczcombatanims.combat.BulletEffectRegistry.reload(manager, null);
                CombatAnimationPlayer.reload(manager);
                TaCZCombatAnims.LOGGER.info("[TaCZ Combat Anims] reloaded on the client thread: {} configs",
                        CombatAnimRegistry.size());
            } catch (Exception e) {
                TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] client reload failed", e);
            }
        }));
        double ms = (System.nanoTime() - startedAt) / 1_000_000.0;
        sendResults(context, ms);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal("===== TaCZ Combat Anims 状态 =====").withStyle(ChatFormatting.GOLD));
        source.sendSystemMessage(Component.literal("已加载战斗动画配置: " + CombatAnimRegistry.size() + " 个"));
        if (CombatAnimRegistry.view().isEmpty()) {
            source.sendSystemMessage(Component.literal("（未发现任何 assets/<命名空间>/combat/<枪械ID>_combat.json）")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            for (Entry<ResourceLocation, CombatAnimData> entry : CombatAnimRegistry.view().entrySet()) {
                CombatAnimData data = entry.getValue();
                String line = String.format("  · 枪 %s | 启用=%s | 近战=%s | 动画文件=%s | 映射=%d 条",
                        entry.getKey(), data.isEnabled(), data.isWeaponKnife(), data.getPlayerAnimationFile(),
                        data.getAnimations() == null ? 0 : data.getAnimations().size());
                source.sendSystemMessage(Component.literal(line)
                        .withStyle(data.isEnabled() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            for (String line : CombatAnimationPlayer.describeBackends()) {
                source.sendSystemMessage(Component.literal("  · " + line).withStyle(ChatFormatting.AQUA));
            }
        });
        return 1;
    }

    private static void sendResults(CommandContext<CommandSourceStack> context, double ms) {
        CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal(String.format("[TaCZ Combat Anims] 重载完成，耗时 %.2f ms", ms))
                .withStyle(ChatFormatting.GREEN));
        int configs = CombatAnimRegistry.size();
        source.sendSystemMessage(Component.literal("  战斗动画配置: " + configs + " 个"));
        if (configs == 0) {
            source.sendSystemMessage(Component.literal(
                    "  提示: 未找到任何 combat 配置。请检查枪包内是否存在 assets/<命名空间>/combat/<枪械ID>_combat.json")
                    .withStyle(ChatFormatting.YELLOW));
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (!CombatAnimationPlayer.hasAnyPlayerAnimation()) {
                source.sendSystemMessage(Component.literal(CombatAnimationPlayer.hasPlayerAnimator()
                                ? "  提示: 没有任何作者动画文件被加载。检查 player_animation_file 是否指向 assets/<命名空间>/player_animator/ 下的文件"
                                : "  提示: 未安装 Player Animator，人体动画已跳过（其他功能正常）")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                source.sendSystemMessage(Component.literal("  可用作者动画: " + CombatAnimationPlayer.listPlayerAnimations())
                        .withStyle(ChatFormatting.AQUA));
            }
        });
    }
}
