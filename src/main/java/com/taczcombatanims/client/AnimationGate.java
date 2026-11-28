package com.taczcombatanims.client;

import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import java.util.IdentityHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * 「我们在播动画时，Player Animator 里只留我们这一层」的登记表。
 *
 * <p>Player Animator 把每个玩家的动画层放在同一个 {@link AnimationStack} 里，按优先级合成；
 * 库没有提供「停用某一层」的 API，也没有公开层列表。所以这里记住「这个 stack 上哪一层是我们的」，
 * 由 {@code AnimationStackMixin} 在合成时把其它层全部跳过（不改别人的数据，随时可恢复）。
 *
 * <p>只在我们的层确实在播时生效：{@link #ours(Object)} 会顺手把已经停掉的登记清掉。
 *
 * <p>1.6.2 起再加一道 {@link #MAX_HOLD_MS} 兜底：正常路径下 {@code KeyframeAnimationPlayer}
 * 播完会自己 {@code stop()}（{@code isActive()} 变 false），但换维度 / 死亡 / 服务器把人踢回来的
 * 那条路走不到 stop，登记就会一直挂着、把别人的动画永远压掉。撑过 10 秒一律视为过期。
 */
public final class AnimationGate {
    /** 一次登记最多挡 10 秒；到点即失效，下一帧恢复正常合成。 */
    private static final long MAX_HOLD_MS = 10_000L;

    private static final Map<AnimationStack, Hold> GATED = new IdentityHashMap<>();

    private AnimationGate() {
    }

    /** 我们这一层的登记时刻，用于超时兜底。 */
    private record Hold(ModifierLayer<IAnimation> layer, long since) {
    }

    /** 我们的层在这个玩家身上开始播了：登记 stack -> 我们的层。 */
    public static void mark(@Nullable AnimationStack stack, @Nullable ModifierLayer<IAnimation> layer) {
        if (stack == null || layer == null) {
            return;
        }
        try {
            GATED.put(stack, new Hold(layer, System.currentTimeMillis()));
        } catch (Throwable ignored) {
            // 动画系统不该因为登记失败而崩
        }
    }

    /** 我们的层停了：解除登记，其它层立刻恢复。 */
    public static void unmark(@Nullable AnimationStack stack) {
        if (stack != null) {
            GATED.remove(stack);
        }
    }

    /**
     * 这个 stack 上属于我们的层；没登记、已经播完或超过 {@link #MAX_HOLD_MS} 返回 null
     * （此时不该压制别人）。
     */
    @Nullable
    public static ModifierLayer<IAnimation> ours(@Nullable Object stack) {
        if (!(stack instanceof AnimationStack key)) {
            return null;
        }
        Hold hold = GATED.get(key);
        if (hold == null) {
            return null;
        }
        if (System.currentTimeMillis() - hold.since() > MAX_HOLD_MS) {
            GATED.remove(key);
            return null;
        }
        try {
            if (!hold.layer().isActive()) {
                GATED.remove(key);
                return null;
            }
        } catch (Throwable t) {
            GATED.remove(key);
            return null;
        }
        return hold.layer();
    }
}
