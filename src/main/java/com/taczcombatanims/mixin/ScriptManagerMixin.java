package com.taczcombatanims.mixin;

import com.tacz.guns.resource.manager.ScriptManager;
import com.taczcombatanims.lua.CombatAnimsLua;
import org.luaj.vm2.Globals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the {@code ca} combat API table to TaCZ's gun pack Lua sandbox. TaCZ builds a fresh
 * {@link Globals} on every resource reload, so the table is installed at the tail of
 * {@code initGlobals} rather than only once.
 */
@Mixin(value = ScriptManager.class, remap = false)
public class ScriptManagerMixin {
    @Shadow(remap = false)
    private Globals globals;

    @Inject(method = "initGlobals", at = @At("TAIL"), remap = false, require = 0)
    private void ca$installLuaApi(CallbackInfo ci) {
        CombatAnimsLua.install(this.globals);
    }
}
