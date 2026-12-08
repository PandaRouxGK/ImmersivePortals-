package qouteall.imm_ptl.core.mixin.common.entity_sync;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Suppresses vanilla entity tracking because ImmPtl manages it ({@link MixinTrackedEntity}).
 * <p>
 * Cancelled at HEAD instead of overwritten: Sable redirects {@code Entity.position()} inside
 * {@code ChunkMap.TrackedEntity#updatePlayer}, so the method body (and that call) must stay for Sable's
 * mixin to apply. With the overwrite, the mixin had to be disabled when Sable is loaded, and vanilla
 * tracking then removed and re-added every entity once per second (Sable's position redirect makes a
 * portal look untrackable), which made portals blink out for a few frames each time.
 */
@Mixin(ChunkMap.TrackedEntity.class)
public abstract class MixinTrackedEntity_SuppressVanilla {

    /**
     * @author qouteall
     * @reason managed by ImmPtl
     */
    @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
    private void ip_suppressUpdatePlayer(ServerPlayer player, CallbackInfo ci) {
        ci.cancel();
    }

    /**
     * @author qouteall
     * @reason managed by ImmPtl
     */
    @Inject(method = "updatePlayers", at = @At("HEAD"), cancellable = true)
    private void ip_suppressUpdatePlayers(List<ServerPlayer> players, CallbackInfo ci) {
        ci.cancel();
    }
}
