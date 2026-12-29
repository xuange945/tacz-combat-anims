package com.taczcombatanims.mixin;

import com.tacz.guns.resource.manager.ScriptManager;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.lua.CombatAnimsLua;
import java.lang.reflect.Field;
import java.util.Map;
import org.luaj.vm2.Globals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds the {@code ca} combat API table to TaCZ's gun pack Lua sandbox.
 *
 * <p>Two ScriptManager layouts exist in the wild:
 * <ul>
 *   <li>1023-073959 (and older): one {@code Globals globals} field, filled by {@code initGlobals()};</li>
 *   <li>1.2.0 / 1.2.0-hotfix2: no field any more — every reload calls {@code createGlobals(Map)}
 *       and uses the returned Globals.</li>
 * </ul>
 * We deliberately do NOT {@code @Shadow} the {@code globals} field: a missing shadow field makes
 * Mixin fail the whole class apply on 1.2.0. Instead each layout is hooked by its own optional
 * injection ({@code require = 0}), and the legacy field is read reflectively.
 */
@Mixin(value = ScriptManager.class, remap = false)
public class ScriptManagerMixin {
    // TaCZ 1.2.0+: prepare() -> createGlobals(Map) -> Globals
    @Inject(method = "createGlobals", at = @At("RETURN"), remap = false, require = 0)
    private void ca$installLuaApi120(Map<String, ?> modules, CallbackInfoReturnable<Globals> cir) {
        try {
            CombatAnimsLua.install(cir.getReturnValue());
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] failed to install ca API into TaCZ 1.2.x globals", t);
        }
    }

    // TaCZ 1023-073959: initGlobals() fills this.globals
    @Inject(method = "initGlobals", at = @At("RETURN"), remap = false, require = 0)
    private void ca$installLuaApiLegacy(CallbackInfo ci) {
        try {
            Field field = ScriptManager.class.getDeclaredField("globals");
            field.setAccessible(true);
            Object value = field.get(this);
            if (value instanceof Globals globals) {
                CombatAnimsLua.install(globals);
            }
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] could not install ca API (legacy ScriptManager): {}", t.toString());
        }
    }
}
