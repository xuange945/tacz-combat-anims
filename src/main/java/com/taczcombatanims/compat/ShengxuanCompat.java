package com.taczcombatanims.compat;

/**
 * 圣宣（第三方 E.G.O 双枪，作者 wula）相关能力的可选桥。
 *
 * <p>公开构建（默认）**不包含** {@code com.taczcombatanims.ink} 包，因此这里全部走反射：
 * 类不存在时安静降级，绝不抛 {@link NoClassDefFoundError}。
 * 需要带圣宣的私有构建时：{@code gradlew build -PincludeShengxuan=true}。
 *
 * <p>圣宣的模型 / 贴图 / 音效 / 枪数据始终由第三方枪包提供，本模组从不打包它们。
 */
public final class ShengxuanCompat {

    private static final String INK_MOD = "com.taczcombatanims.ink.InkMod";
    private static Boolean available;

    private ShengxuanCompat() {
    }

    /** 圣宣支持是否被编进了这个 jar（而不是玩家有没有装枪包）。 */
    public static boolean isBundled() {
        if (available == null) {
            try {
                Class.forName(INK_MOD);
                available = Boolean.TRUE;
            } catch (Throwable t) {
                available = Boolean.FALSE;
            }
        }
        return available.booleanValue();
    }

    /** 初始化圣宣支持（网络通道、渲染钩子）；未编入时什么也不做。 */
    public static void init() {
        if (!isBundled()) {
            return;
        }
        try {
            Class.forName(INK_MOD).getMethod("init").invoke(null);
        } catch (Throwable ignored) {
            // 圣宣支持不可用：不影响其余功能
        }
    }

    /**
     * 这一发子弹是不是「白枪」打出来的（圣宣左右手交替）。
     *
     * @return true = 白，false = 黑；没有圣宣支持时恒为 false
     */
    public static boolean isWhiteBullet(Object bullet) {
        if (bullet == null || !isBundled()) {
            return false;
        }
        try {
            Class<?> c = Class.forName(INK_MOD);
            Object r = c.getMethod("isWhiteBullet", Object.class).invoke(null, bullet);
            return r instanceof Boolean b && b;
        } catch (Throwable t) {
            return false;
        }
    }
}
