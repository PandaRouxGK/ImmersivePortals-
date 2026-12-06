package qouteall.imm_ptl.core.mixin.common.entity_sync;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * Suppresses vanilla entity tracking because ImmPtl manages it.
 *
 * Disabled when Sable is present: Sable redirects {@code Entity.position()} inside
 * {@link ChunkMap.TrackedEntity#updatePlayer(ServerPlayer)} to map sub-level coordinates, and an
 * overwrite would remove the instruction it targets. ImmPtl's own tracking still runs alongside
 * the vanilla one in that case.
 */
@Mixin(ChunkMap.TrackedEntity.class)
public abstract class MixinTrackedEntity_SuppressVanilla {
    @Shadow
    public abstract void broadcastRemoved();
    
    /**
     * @author qouteall
     * @reason managed by ImmPtl
     */
    @Overwrite
    public void updatePlayer(ServerPlayer player) {
        // nothing
    }
    
    /**
     * @author qouteall
     * @reason managed by ImmPtl
     */
    @Overwrite
    public void updatePlayers(List<ServerPlayer> list) {
        // nothing
    }
}
