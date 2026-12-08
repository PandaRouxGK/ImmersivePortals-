package qouteall.imm_ptl.core.compat.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Clears a stale Sable tracking sub-level after a dimension change.
 *
 * Sable stores the sub-level an entity stands on. When Immersive Portals moves the player to the
 * destination dimension, that reference still points at the ship of the departure level until the
 * destination ship is synced, which would make the client send plot coordinates based on the wrong
 * ship. Collision re-establishes the correct tracking as soon as the destination ship is visible.
 */
public final class SableTransitClient {
    private static boolean initialized = false;
    
    private SableTransitClient() {
    }
    
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        
        ClientTickEvents.END_CLIENT_TICK.register(SableTransitClient::tick);

        SablePortalStraddleRenderer.init();
    }
    
    private static void tick(Minecraft minecraft) {
        if (minecraft.level == null) {
            return;
        }
        
        onPlayerChangedDimension(minecraft.player);
    }
    
    /**
     * Called as soon as Immersive Portals moves the local player to another dimension, before the
     * next movement packet is sent.
     */
    public static void onPlayerChangedDimension(LocalPlayer player) {
        if (player == null) {
            return;
        }
        
        SubLevel tracked = Sable.HELPER.getTrackingSubLevel(player);
        if (tracked != null && tracked.getLevel() != player.level()) {
            ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        }
    }
}
