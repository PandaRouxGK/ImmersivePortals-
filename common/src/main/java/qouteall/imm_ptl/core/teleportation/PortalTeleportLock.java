package qouteall.imm_ptl.core.teleportation;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Stops the same crossing from being detected twice in a row.
 * <p>
 * A player may stand in the middle of a portal, half on each side, and look through it. His position is then
 * on the destination plane, so a naive crossing test sees him go through on the next tick, and the two sides
 * send him back and forth. Pushing him out of the plane fixed the symptom and lost the feature.
 * <p>
 * This lock is the real fix: after a teleport the entity is locked while it stays in the arrival zone, and for
 * a few ticks after it leaves. The lock uses the entity portal cooldown of the game ({@code PortalCooldown}),
 * the same field vanilla nether portals read, so every teleport path respects it.
 */
public final class PortalTeleportLock {
    /**
     * Ticks blocked after the entity leaves the arrival zone. Without it, an entity that leaves the zone and
     * comes back within the same tick is sent again.
     */
    private static final int RELEASE_TICKS = 5;

    /**
     * Half size, in blocks, of the extra space around the arrival box that still counts as "in the portal".
     */
    private static final double ZONE_MARGIN = 0.8;

    private record Zone(ResourceKey<Level> dimension, AABB box) {}

    private static final Map<Entity, Zone> ZONES = new WeakHashMap<>();

    private PortalTeleportLock() {}

    /**
     * Call right after the entity has been placed on the other side.
     */
    public static void arm(Entity entity, ResourceKey<Level> dimension) {
        ZONES.put(entity, new Zone(dimension, entity.getBoundingBox().inflate(ZONE_MARGIN)));
        entity.setPortalCooldown(RELEASE_TICKS);
    }

    /**
     * @return true if a teleport of this entity must be ignored right now
     */
    public static boolean isLocked(@Nullable Entity entity) {
        if (entity == null) {
            return false;
        }

        Zone zone = ZONES.get(entity);

        if (zone == null) {
            return entity.isOnPortalCooldown();
        }

        boolean inZone = entity.level().dimension() == zone.dimension()
            && zone.box().intersects(entity.getBoundingBox());

        if (!inZone) {
            ZONES.remove(entity);
            return entity.isOnPortalCooldown();
        }

        // stay locked as long as the entity stands in the arrival zone
        if (entity.getPortalCooldown() < RELEASE_TICKS) {
            entity.setPortalCooldown(RELEASE_TICKS);
        }
        return true;
    }

    /**
     * For the log: what the lock holds, if anything.
     */
    public static String describe(Entity entity) {
        Zone zone = ZONES.get(entity);
        if (zone == null) {
            return "cooldown=" + entity.getPortalCooldown();
        }
        return "zone=" + zone.dimension().identifier() + " " + zone.box() + " cooldown=" + entity.getPortalCooldown();
    }
}
