package qouteall.imm_ptl.core.compat.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Lets Immersive Portals' chunk broadcast see the players tracking a Sable sub-level.
 * <p>
 * Sable stores a sub-level's blocks in a plot, a reserved chunk region of the parent level at a fixed, far away
 * position. Its chunks are therefore not in any player's chunk tracking view: vanilla (and Immersive Portals) chunk
 * tracking only knows the chunks around the player. Sable routes the packets of a plot chunk through
 * {@link SubLevelContainer#getPlayersTracking(ChunkPos)} in {@code ChunkMap.getPlayers}.
 * <p>
 * Immersive Portals redirects the {@code ChunkHolder.PlayerProvider#getPlayers} call inside
 * {@code ChunkHolder.broadcastChanges} to its own tracking (see {@code MixinChunkHolder}), which bypasses that routing
 * and leaves block updates, light updates and block entity updates of a sub-level broadcast to nobody. This helper is
 * used by that redirect to keep sending to the sub-level's trackers.
 */
public final class SableChunkBroadcastCompat {
    private SableChunkBroadcastCompat() {
    }

    /**
     * @return the players tracking the sub-level that owns this plot chunk, or null when the chunk is not part of a
     * Sable plot (and the chunk should be handled by the normal chunk tracking).
     */
    public static @Nullable List<ServerPlayer> getPlotTrackingPlayers(ServerLevel level, ChunkPos chunkPos) {
        final SubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null || !container.inBounds(chunkPos)) {
            return null;
        }
        return container.getPlayersTracking(chunkPos);
    }
}
