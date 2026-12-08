package qouteall.imm_ptl.core.mixin.common.mc_util;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * A sub-level moved through a portal keeps its UUID but is allocated in a free plot of the
 * destination level. That plot slot may already be occupied on the client by a stale copy of the
 * same sub-level (duplicate tracking packet) or by a previously tracked sub-level (reused slot).
 * Sable's allocation throws in that case, which disconnects the client. Reuse or replace instead.
 */
@Mixin(SubLevelContainer.class)
public abstract class MixinSubLevelContainer_ClientAllocate {
    @Shadow
    public abstract SubLevel getSubLevel(int x, int z);
    
    @Shadow
    public abstract void removeSubLevel(SubLevel subLevel, SubLevelRemovalReason reason);
    
    @Shadow
    public abstract Level getLevel();
    
    @Inject(method = "allocateSubLevel", at = @At("HEAD"), cancellable = true)
    private void ip_reuseOrReplacePlot(
        UUID uuid, int x, int z, Pose3d pose, CallbackInfoReturnable<SubLevel> cir
    ) {
        if (!this.getLevel().isClientSide()) {
            return;
        }
        
        SubLevel existing = this.getSubLevel(x, z);
        if (existing == null) {
            return;
        }
        
        if (existing.getUniqueId().equals(uuid)) {
            cir.setReturnValue(existing);
        }
        else {
            this.removeSubLevel(existing, SubLevelRemovalReason.REMOVED);
        }
    }
}
