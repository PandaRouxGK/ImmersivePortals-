package qouteall.imm_ptl.core.compat.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import dev.ryanhcode.sable.util.SableNBTUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Moves Sable sub-levels between dimensions when they cross an Immersive Portals portal.
 *
 * <p>The crossing is a hand-off: the ship stays whole in its own dimension until its centre passes
 * the portal plane, then it is serialized, re-allocated in the destination level and given the pose
 * and speed it would have had if it had kept moving through the portal. Entities standing on it,
 * and the players tracking it, are moved with it. The ship is never split between two dimensions,
 * so the halves of a ship are never simulated (or collided) in two levels at once.
 *
 * <p>Before the ship is placed, the arrival area is searched for a spot where the hull overlaps no
 * terrain and no other sub-level; the smallest such shift from the exact mapped pose wins. When no
 * room is found nearby the crossing is refused and the ship is pushed back out of the portal, so a
 * ship is never dropped inside a wall.
 */
public final class SableSubLevelTransit {
    private static final Logger LOGGER = LoggerFactory.getLogger("immersive_portals/sable");
    
    private static final String TAG = "[ip-sable] ";
    
    /**
     * Extra room around the portal opening used when testing whether the ship's centre is inside it.
     */
    private static final double OPENING_MARGIN = 2.0;
    
    /**
     * How far around the portal the ship is considered, on top of the ship's own size.
     */
    private static final double SEARCH_MARGIN = 8.0;
    
    /**
     * How far from the exact arrival pose the clearance search may look for a free spot.
     */
    private static final double MAX_ARRIVAL_SHIFT = 4.0;
    
    /**
     * Step of the clearance search, in blocks.
     */
    private static final double ARRIVAL_SHIFT_STEP = 0.5;
    
    /**
     * Vertical offsets tried at every step of the clearance search.
     */
    private static final double[] ARRIVAL_LIFTS = {0.0, 1.0, 2.0, 3.0, 4.0, 6.0};
    
    /**
     * Guards the clearance search against a pathological hull size.
     */
    private static final long MAX_BLOCK_CHECKS = 4_000_000L;
    
    /**
     * A ship that just arrived keeps this cooldown before it may cross again.
     */
    private static final int CROSSING_COOLDOWN_TICKS = 60;
    
    private static final Map<UUID, Map<UUID, Double>> LAST_PLANE_DISTANCE = new HashMap<>();
    
    /**
     * Where each ship's centre was at the previous tick.
     */
    private static final Map<UUID, Vec3> LAST_CENTER = new HashMap<>();
    
    /**
     * Ships that just arrived and must leave the portal mouth before they may cross again.
     */
    private static final Set<UUID> SUPPRESSED = new HashSet<>();
    
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();
    
    /**
     * Ships that just arrived are kept loaded for a few seconds: nothing tracks them yet, and Sable
     * would otherwise put a ship that comes to rest in the destination level back into holding.
     */
    private static final Map<UUID, ArrivalTicket> ARRIVAL_TICKETS = new HashMap<>();
    
    private static final int ARRIVAL_TICKET_TICKS = 200;
    
    private static final class ArrivalTicket {
        final ResourceKey<Level> dimension;
        int ticksLeft;
        
        ArrivalTicket(ResourceKey<Level> dimension, int ticksLeft) {
            this.dimension = dimension;
            this.ticksLeft = ticksLeft;
        }
    }
    
    private static boolean initialized = false;
    
    private static long tickCounter = 0;
    
    private SableSubLevelTransit() {
    }
    
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(SableSubLevelTransit::tick);
        LOGGER.info(TAG + "Sable sub-level portal transit enabled");
    }
    
    /**
     * @return whether the chunk belongs to a Sable sub-level plot. Plot chunk packets are sent by
     * Sable's own tracking system and are not always decodable by IPC's vanilla chunk storage.
     */
    public static boolean isPlotChunk(Level level, ChunkPos pos) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        return container != null && container.inBounds(pos);
    }
    
    /**
     * Whether the entity is standing on (or locked to) a Sable sub-level.
     * Such entities must not be teleported by a portal on their own: the ship carries them.
     */
    public static boolean isTrackingSubLevel(Entity entity) {
        if (entity instanceof ServerPlayer) {
            // a rider is only standing on the ship: let the portal teleport the player itself, as
            // it does for any player, so riders cross with their ship instead of being left behind
            return false;
        }
        return Sable.HELPER.getTrackingSubLevel(entity) != null;
    }
    
    private static void tick(MinecraftServer server) {
        tickCounter++;
        
        expireArrivalTickets(server);
        
        Set<UUID> seenShips = new HashSet<>();
        
        for (ServerLevel level : server.getAllLevels()) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) {
                continue;
            }
            
            // the container returns its live list; copy it because a transfer removes an entry
            for (ServerSubLevel ship : List.copyOf(container.getAllSubLevels())) {
                if (ship.isRemoved()) {
                    continue;
                }
                seenShips.add(ship.getUniqueId());
                tickShip(level, ship);
            }
        }
        
        LAST_PLANE_DISTANCE.keySet().retainAll(seenShips);
        LAST_CENTER.keySet().retainAll(seenShips);
        SUPPRESSED.retainAll(seenShips);
        COOLDOWN_UNTIL.keySet().retainAll(seenShips);
    }
    
    private static void tickShip(ServerLevel level, ServerSubLevel ship) {
        Pose3d pose = ship.logicalPose();
        Vec3 center = new Vec3(
            pose.position().x, pose.position().y, pose.position().z
        );
        
        AABB hull = toAabb(ship.boundingBox());
        double searchRange = Math.max(
            hull.getXsize(), Math.max(hull.getYsize(), hull.getZsize())
        ) + SEARCH_MARGIN;
        
        List<Portal> portals = IPMcHelper.getNearbyPortals(level, center, searchRange).toList();
        if (portals.isEmpty()) {
            forgetShip(ship);
            return;
        }
        
        UUID shipId = ship.getUniqueId();
        Map<UUID, Double> distances = LAST_PLANE_DISTANCE.computeIfAbsent(
            shipId, k -> new HashMap<>()
        );
        // the centre of the previous tick, to find where the hull passed the plane even when a
        // fast ship crosses the whole band in one tick
        Vec3 previousCenter = LAST_CENTER.get(shipId);
        Set<UUID> seenPortals = new HashSet<>();
        boolean touchingAnyPortal = false;
        
        for (Portal portal : portals) {
            if (portal.isRemoved() || !isCrossable(portal, level)) {
                continue;
            }
            
            double distance = portal.getDistanceToPlane(center);
            seenPortals.add(portal.getUUID());
            if (hullOverlapsOpening(portal, hull, distance)) {
                touchingAnyPortal = true;
            }
            
            Double previous = distances.put(portal.getUUID(), distance);
            if (SUPPRESSED.contains(shipId)) {
                // the ship is still in the mouth of the portal it came out of
                continue;
            }
            if (previous == null || previousCenter == null
                || !planeCrossed(previous, distance)) {
                continue;
            }
            Vec3 crossingPoint = interpolateCrossing(previousCenter, center, previous, distance);
            if (!isCenterInOpening(portal, crossingPoint)) {
                continue;
            }
            Long cooldownUntil = COOLDOWN_UNTIL.get(shipId);
            if (cooldownUntil != null && tickCounter < cooldownUntil) {
                continue;
            }
            
            if (transfer(ship, portal, previous)) {
                return;
            }
        }
        
        if (!touchingAnyPortal) {
            SUPPRESSED.remove(shipId);
        }
        
        distances.keySet().retainAll(seenPortals);
        LAST_CENTER.put(shipId, center);
    }
    
    private static void expireArrivalTickets(MinecraftServer server) {
        if (ARRIVAL_TICKETS.isEmpty()) {
            return;
        }
        
        java.util.Iterator<Map.Entry<UUID, ArrivalTicket>> iterator = ARRIVAL_TICKETS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ArrivalTicket> entry = iterator.next();
            ArrivalTicket ticket = entry.getValue();
            if (--ticket.ticksLeft > 0) {
                continue;
            }
            
            ServerLevel level = server.getLevel(ticket.dimension);
            ServerSubLevelContainer container = level == null ? null : SubLevelContainer.getContainer(level);
            if (container != null) {
                for (ServerSubLevel ship : container.getAllSubLevels()) {
                    if (ship.getUniqueId().equals(entry.getKey())) {
                        container.removeForceLoadTicket(
                            ship, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE
                        );
                        break;
                    }
                }
            }
            iterator.remove();
        }
    }
    
    private static void forgetShip(ServerSubLevel ship) {
        UUID shipId = ship.getUniqueId();
        LAST_PLANE_DISTANCE.remove(shipId);
        LAST_CENTER.remove(shipId);
        SUPPRESSED.remove(shipId);
    }
    
    /**
     * @return the centre of the ship at the moment it passes the portal plane, between the last two
     * ticks. A ship fast enough to clear the portal in a single tick never overlaps the plane in
     * any tick, so the crossing can only be found by interpolating.
     */
    private static Vec3 interpolateCrossing(
        Vec3 previousCenter, Vec3 center, double previousDistance, double distance
    ) {
        double denominator = previousDistance - distance;
        if (Math.abs(denominator) < 1.0E-9) {
            return center;
        }
        double fraction = Math.min(Math.max(previousDistance / denominator, 0.0), 1.0);
        return previousCenter.lerp(center, fraction);
    }
    
    /**
     * @return whether both ends of the portal are in loaded server levels, the portal is a plain
     * scale-1 doorway between two dimensions, and the ship is allowed to use it.
     */
    private static boolean isCrossable(Portal portal, ServerLevel fromLevel) {
        if (!portal.isInteractable()) {
            return false;
        }
        if (portal.getDestDim().equals(fromLevel.dimension())) {
            return false;
        }
        // scaling the ship itself is out of scope; Nether portals are unscaled
        return Math.abs(portal.getScale() - 1.0) <= 1.0E-6;
    }
    
    private static boolean planeCrossed(double previous, double current) {
        return (previous > 0.0 && current <= 0.0) || (previous < 0.0 && current >= 0.0);
    }
    
    /**
     * @return whether the ship's hull reaches the portal plane inside the face of the portal, i.e.
     * whether part of the ship is already passing through the opening.
     */
    private static boolean hullOverlapsOpening(Portal portal, AABB hull, double centerPlaneDistance) {
        double halfDepth = 0.5 * (
            Math.abs(portal.getNormal().x) * hull.getXsize()
                + Math.abs(portal.getNormal().y) * hull.getYsize()
                + Math.abs(portal.getNormal().z) * hull.getZsize()
        );
        if (Math.abs(centerPlaneDistance) > halfDepth + 0.5) {
            return false;
        }
        
        Vec3 center = hull.getCenter();
        Vec3 relative = center.subtract(portal.getOriginPos());
        double alongWidth = relative.dot(portal.getAxisW());
        double alongHeight = relative.dot(portal.getAxisH());
        double halfWidth = 0.5 * hull.getXsize() + 0.5 * hull.getZsize();
        
        return Math.abs(alongWidth) <= portal.getWidth() * 0.5 + halfWidth
            && Math.abs(alongHeight) <= portal.getHeight() * 0.5 + hull.getYsize();
    }
    
    private static boolean isCenterInOpening(Portal portal, Vec3 center) {
        Vec3 relative = center.subtract(portal.getOriginPos());
        double alongWidth = relative.dot(portal.getAxisW());
        double alongHeight = relative.dot(portal.getAxisH());
        
        return Math.abs(alongWidth) <= portal.getWidth() * 0.5 + OPENING_MARGIN
            && Math.abs(alongHeight) <= portal.getHeight() * 0.5 + OPENING_MARGIN;
    }
    
    private static boolean transfer(ServerSubLevel ship, Portal portal, double previousDistance) {
        if (!(ship.getLevel() instanceof ServerLevel fromLevel)) {
            return false;
        }
        if (!(portal.getDestinationWorld() instanceof ServerLevel toLevel)) {
            return false;
        }
        if (fromLevel == toLevel) {
            return false;
        }
        
        java.util.Collection<ServerSubLevel> chain = SubLevelHelper.getLoadingDependencyChain(ship);
        
        // jointed ships cannot be split: only transfer independent sub-levels for now. The loading
        // chain also lists unrelated sub-levels of the same level, so only a member that actually
        // touches the hull makes this ship jointed.
        AABB ownHull = toAabb(ship.boundingBox()).inflate(0.05);
        if (chain.stream().anyMatch(member -> !member.getUniqueId().equals(ship.getUniqueId())
            && toAabb(member.boundingBox()).intersects(ownHull))) {
            LOGGER.info(
                TAG + "Not transferring sub-level {} through portal {}: it is linked to other sub-levels {}",
                ship.getUniqueId(), portal.getUUID(),
                chain.stream().map(member -> member.getUniqueId()
                    + "@" + member.getLevel().dimension().identifier()
                    + toAabb(member.boundingBox())).toList()
            );
            return false;
        }
        
        ServerSubLevelContainer toContainer = SubLevelContainer.getContainer(toLevel);
        if (toContainer == null) {
            return false;
        }
        
        Pose3d sourcePose = ship.logicalPose();
        Vec3 sourceCenter = new Vec3(
            sourcePose.position().x, sourcePose.position().y, sourcePose.position().z
        );
        AABB sourceHull = toAabb(ship.boundingBox());
        
        Vector3d linearVelocity = new Vector3d();
        Vector3d angularVelocity = new Vector3d();
        RigidBodyHandle handle = RigidBodyHandle.of(ship);
        if (handle != null) {
            handle.getLinearVelocity(linearVelocity);
            handle.getAngularVelocity(angularVelocity);
        }
        
        Vec3 mappedPosition = portal.transformPoint(sourceCenter);
        Vec3 mappedVelocity = portal.transformLocalVec(
            new Vec3(linearVelocity.x, linearVelocity.y, linearVelocity.z)
        );
        Vec3 mappedAngularVelocity = portal.transformLocalVec(
            new Vec3(angularVelocity.x, angularVelocity.y, angularVelocity.z)
        );
        
        Quaterniond portalRotation = new Quaterniond();
        if (portal.getRotationD() != null) {
            portalRotation.set(
                portal.getRotationD().x,
                portal.getRotationD().y,
                portal.getRotationD().z,
                portal.getRotationD().w
            );
        }
        Quaterniond mappedOrientation = new Quaterniond(portalRotation)
            .mul(new Quaterniond(sourcePose.orientation()));
        
        AABB mappedHull = mapHull(portal, sourceHull);
        Vec3 travel = mappedVelocity.lengthSqr() > 1.0E-4
            ? mappedVelocity.normalize()
            : portal.transformLocalVec(portal.getNormal()).normalize();
        
        Vec3 shift = findArrivalShift(toLevel, toContainer, ship, mappedHull, travel);
        if (shift == null) {
            LOGGER.warn(
                TAG + "Refusing crossing of sub-level {} to {}: no free room near the portal",
                ship.getUniqueId(), toLevel.dimension().identifier()
            );
            pushBack(ship, portal, previousDistance);
            return false;
        }
        
        Vec3 arrivalPosition = mappedPosition.add(shift);
        
        SubLevelData data = SubLevelSerializer.toData(ship, List.of());
        CompoundTag fullTag = data.fullTag();
        CompoundTag plotTag = fullTag.getCompoundOrEmpty("plot");
        
        int oldPlotX = plotTag.getIntOr("plot_x", 0);
        int oldPlotZ = plotTag.getIntOr("plot_z", 0);
        int[] slot = findFreePlot(toContainer, oldPlotX, oldPlotZ);
        if (slot == null) {
            LOGGER.warn(
                TAG + "Cannot transfer sub-level {}: no free plot in {}",
                ship.getUniqueId(), toLevel.dimension().identifier()
            );
            pushBack(ship, portal, previousDistance);
            return false;
        }
        
        // The plot stores its sections at indices relative to the level's minimum build height.
        // The Overworld (min y -64) and the Nether (min y 0) do not agree, so the sections are
        // re-keyed; without this the ship's blocks land outside the level and its collider is empty.
        int sourceMinY = fromLevel.getMinY();
        int destMinY = toLevel.getMinY();
        int destSectionCount = toLevel.getSectionsCount();
        int[] usedSections = usedSectionRange(plotTag);
        int sectionShift = (sourceMinY - destMinY) >> 4;
        if (usedSections != null) {
            if (usedSections[0] + sectionShift < 0) {
                sectionShift = -usedSections[0];
            }
            if (usedSections[1] + sectionShift >= destSectionCount) {
                sectionShift = destSectionCount - 1 - usedSections[1];
            }
            rekeySections(plotTag, sectionShift);
        }
        plotTag.putInt("min_section_y", toLevel.getMinSectionY());
        
        int shiftX = 0;
        int shiftZ = 0;
        int shiftY = usedSections == null ? 0 : (destMinY - sourceMinY) + (sectionShift << 4);
        if (slot[0] != oldPlotX || slot[1] != oldPlotZ) {
            int plotBlocks = 1 << (toContainer.getLogPlotSize() + 4);
            shiftX = (slot[0] - oldPlotX) * plotBlocks;
            shiftZ = (slot[1] - oldPlotZ) * plotBlocks;
            plotTag.putInt("plot_x", slot[0]);
            plotTag.putInt("plot_z", slot[1]);
            offsetBlockCoordinates(plotTag, shiftX, shiftY, shiftZ);
        }
        else if (shiftY != 0) {
            offsetBlockCoordinates(plotTag, 0, shiftY, 0);
        }
        
        Pose3d mappedPose = SableNBTUtils.readPose3d(fullTag.getCompoundOrEmpty("pose"));
        mappedPose.position().set(arrivalPosition.x, arrivalPosition.y, arrivalPosition.z);
        mappedPose.orientation().premul(portalRotation);
        mappedPose.rotationPoint().add(shiftX, shiftY, shiftZ);
        fullTag.put("pose", SableNBTUtils.writePose3d(mappedPose));
        refreshWorldBounds(fullTag);
        
        SubLevelData edited = SubLevelSerializer.fromData(fullTag);
        if (edited == null) {
            LOGGER.warn(
                TAG + "Cannot rebuild sub-level data for {} in {}",
                ship.getUniqueId(), toLevel.dimension().identifier()
            );
            pushBack(ship, portal, previousDistance);
            return false;
        }
        
        ServerSubLevel moved = SubLevelSerializer.fullyLoad(toLevel, edited);
        if (moved == null) {
            LOGGER.warn(
                TAG + "Cannot load sub-level {} in {}",
                ship.getUniqueId(), toLevel.dimension().identifier()
            );
            pushBack(ship, portal, previousDistance);
            return false;
        }
        
        RigidBodyHandle movedHandle = RigidBodyHandle.of(moved);
        if (movedHandle != null) {
            // the tag carries the source velocity; bring it to the speed the portal maps to
            Vector3d currentLinear = movedHandle.getLinearVelocity(new Vector3d());
            Vector3d currentAngular = movedHandle.getAngularVelocity(new Vector3d());
            movedHandle.addLinearAndAngularVelocity(
                new Vector3d(mappedVelocity.x, mappedVelocity.y, mappedVelocity.z).sub(currentLinear),
                new Vector3d(
                    mappedAngularVelocity.x, mappedAngularVelocity.y, mappedAngularVelocity.z
                ).sub(currentAngular)
            );
        }
        
        if (ship.getName() != null) {
            moved.setName(ship.getName());
        }
        if (ship.getUserDataTag() != null) {
            moved.setUserDataTag(ship.getUserDataTag());
        }
        
        moved.updateBoundingBox();
        moved.forceUpdateGlobalBounds();
        
        UUID shipId = ship.getUniqueId();
        toContainer.addForceLoadTicket(
            moved, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE
        );
        ARRIVAL_TICKETS.put(shipId, new ArrivalTicket(toLevel.dimension(), ARRIVAL_TICKET_TICKS));
        
        int carried = carryCargo(
            ship, portal, fromLevel, toLevel, sourceCenter, moved
        );
        
        SubLevelContainer fromContainer = SubLevelContainer.getContainer(fromLevel);
        if (fromContainer != null) {
            fromContainer.removeSubLevel(ship, SubLevelRemovalReason.REMOVED);
        }
        
        SUPPRESSED.add(shipId);
        COOLDOWN_UNTIL.put(shipId, tickCounter + CROSSING_COOLDOWN_TICKS);
        LAST_PLANE_DISTANCE.remove(shipId);
        
        LOGGER.info(
            TAG + "Transferred sub-level {} from {} to {} ({} entities, shifted {} blocks)",
            shipId, fromLevel.dimension().identifier(), toLevel.dimension().identifier(),
            carried, String.format(java.util.Locale.ROOT, "%.2f", shift.length())
        );
        
        return true;
    }
    
    /**
     * Moves the entities standing on the ship before its source plot is removed, so nothing is
     * dropped in the departure dimension.
     */
    private static int carryCargo(
        ServerSubLevel ship,
        Portal portal,
        ServerLevel fromLevel,
        ServerLevel toLevel,
        Vec3 sourceShipPos,
        ServerSubLevel destinationShip
    ) {
        Pose3d destPose = destinationShip.logicalPose();
        Vec3 destShipPos = new Vec3(
            destPose.position().x, destPose.position().y, destPose.position().z
        );
        AABB cargoBounds = toAabb(ship.boundingBox()).inflate(1.5);
        // players are left to the portal's own player teleportation (see isTrackingSubLevel)
        List<Entity> cargo = new ArrayList<>(fromLevel.getEntitiesOfClass(
            Entity.class,
            cargoBounds,
            entity -> !(entity instanceof Portal)
                && !(entity instanceof ServerPlayer)
                && !entity.isRemoved()
                && entity.getBoundingBox().minY >= cargoBounds.minY - 1.0
        ));
        
        for (Entity entity : cargo) {
            // keep every passenger at the same place on the deck: the offset to the ship is carried
            // through the portal, so nobody lands beside the ship or falls off it
            Vec3 offset = entity.position().subtract(sourceShipPos);
            Vec3 mappedOffset = portal.transformLocalVec(offset);
            Vec3 mappedFeet = destShipPos.add(mappedOffset);
            
            if (entity.getVehicle() != null) {
                entity.stopRiding();
            }
            ServerTeleportationManager.teleportEntityGeneral(entity, mappedFeet, toLevel);
            
            // re-attach the passenger to the destination ship: Sable then carries them with the
            // new hull instead of the stale link to the source one
            if (entity instanceof EntityMovementExtension movement) {
                movement.sable$setTrackingSubLevel(destinationShip);
            }
        }
        
        return cargo.size();
    }
    
    /**
     * @return the shift from the exact mapped pose to the nearest spot where the hull overlaps no
     * terrain and no other sub-level, or null when there is no room within
     * {@link #MAX_ARRIVAL_SHIFT}.
     */
    private static Vec3 findArrivalShift(
        ServerLevel level,
        ServerSubLevelContainer container,
        ServerSubLevel moving,
        AABB mappedHull,
        Vec3 travel
    ) {
        // a clear spot over a hole drops the ship into the cave (or the lava) below, so a spot
        // with ground underneath wins over a merely empty one
        for (boolean requireGround : new boolean[]{true, false}) {
            Vec3 found = searchArrivalShift(
                level, container, moving, mappedHull, travel, requireGround
            );
            if (found != null) {
                return found;
            }
        }
        return null;
    }
    
    private static Vec3 searchArrivalShift(
        ServerLevel level,
        ServerSubLevelContainer container,
        ServerSubLevel moving,
        AABB mappedHull,
        Vec3 travel,
        boolean requireGround
    ) {
        for (double distance = 0.0; distance <= MAX_ARRIVAL_SHIFT; distance += ARRIVAL_SHIFT_STEP) {
            Vec3 forward = travel.scale(distance);
            for (double lift : ARRIVAL_LIFTS) {
                Vec3 shift = forward.add(0.0, lift, 0.0);
                AABB moved = mappedHull.move(shift);
                if (isAreaClear(level, container, moving, moved)
                    && (!requireGround || hasGroundBelow(level, moved))) {
                    return shift;
                }
            }
            if (distance > 0.0) {
                // the exact pose may sit in a wall behind the destination portal
                Vec3 backward = travel.scale(-distance);
                for (double lift : ARRIVAL_LIFTS) {
                    Vec3 shift = backward.add(0.0, lift, 0.0);
                    AABB moved = mappedHull.move(shift);
                    if (isAreaClear(level, container, moving, moved)
                        && (!requireGround || hasGroundBelow(level, moved))) {
                        return shift;
                    }
                }
            }
        }
        return null;
    }
    
    /**
     * @return whether there is something solid to rest on under the hull, sampled on a grid of the
     * hull's footprint within a few blocks below it.
     */
    private static boolean hasGroundBelow(ServerLevel level, AABB hull) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int from = (int) Math.floor(hull.minY) - 1;
        int to = (int) Math.floor(hull.minY) - 4;
        for (double fx = 0.1; fx <= 0.91; fx += 0.4) {
            for (double fz = 0.1; fz <= 0.91; fz += 0.4) {
                double x = hull.minX + (hull.maxX - hull.minX) * fx;
                double z = hull.minZ + (hull.maxZ - hull.minZ) * fz;
                for (int y = from; y >= to; y--) {
                    pos.set((int) Math.floor(x), y, (int) Math.floor(z));
                    if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
    
    private static boolean isAreaClear(
        ServerLevel level,
        ServerSubLevelContainer container,
        ServerSubLevel moving,
        AABB box
    ) {
        for (ServerSubLevel other : container.getAllSubLevels()) {
            if (other == moving || other.isRemoved()) {
                continue;
            }
            if (toAabb(other.boundingBox()).intersects(box)) {
                return false;
            }
        }
        
        int minX = (int) Math.floor(box.minX);
        int minY = (int) Math.max(Math.floor(box.minY), level.getMinY());
        int minZ = (int) Math.floor(box.minZ);
        int maxX = (int) Math.ceil(box.maxX);
        int maxY = (int) Math.min(Math.ceil(box.maxY), level.getMaxY());
        int maxZ = (int) Math.ceil(box.maxZ);
        
        if (box.minY < level.getMinY() || box.maxY > level.getMaxY()) {
            return false;
        }
        
        long checks = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.getCollisionShape(level, pos).isEmpty()) {
                        return false;
                    }
                    checks++;
                    if (checks > MAX_BLOCK_CHECKS) {
                        LOGGER.warn(
                            TAG + "Clearance search stopped after {} blocks for a {}x{}x{} hull",
                            checks, box.getXsize(), box.getYsize(), box.getZsize()
                        );
                        return true;
                    }
                }
            }
        }
        return true;
    }
    
    /**
     * Sends a ship whose crossing was refused back out of the portal so it does not sit in the
     * opening and retry every tick.
     */
    private static void pushBack(ServerSubLevel ship, Portal portal, double previousDistance) {
        RigidBodyHandle handle = RigidBodyHandle.of(ship);
        if (handle != null) {
            // send the ship back to the side it came from, not further through the portal
            double side = previousDistance >= 0.0 ? 1.0 : -1.0;
            Vec3 normal = portal.getNormal();
            Vector3d push = new Vector3d(normal.x, normal.y, normal.z).mul(0.75 * side);
            handle.addLinearAndAngularVelocity(push, new Vector3d());
        }
        
        UUID shipId = ship.getUniqueId();
        SUPPRESSED.add(shipId);
        COOLDOWN_UNTIL.put(shipId, tickCounter + CROSSING_COOLDOWN_TICKS);
    }
    
    /**
     * @return the axis-aligned box of the hull once mapped through the portal, i.e. where the ship
     * would be in the destination level at the exact mapped pose.
     */
    private static AABB mapHull(Portal portal, AABB hull) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        
        for (int i = 0; i < 8; i++) {
            Vec3 corner = new Vec3(
                (i & 1) == 0 ? hull.minX : hull.maxX,
                (i & 2) == 0 ? hull.minY : hull.maxY,
                (i & 4) == 0 ? hull.minZ : hull.maxZ
            );
            Vec3 mapped = portal.transformPoint(corner);
            minX = Math.min(minX, mapped.x);
            minY = Math.min(minY, mapped.y);
            minZ = Math.min(minZ, mapped.z);
            maxX = Math.max(maxX, mapped.x);
            maxY = Math.max(maxY, mapped.y);
            maxZ = Math.max(maxZ, mapped.z);
        }
        
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
    
    private static AABB toAabb(BoundingBox3dc box) {
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }
    
    /**
     * @return the plot slot to load into, preferring the one the ship used in the source level, or
     * null when the destination has none free.
     */
    private static int[] findFreePlot(ServerSubLevelContainer container, int preferredX, int preferredZ) {
        int side = 1 << container.getLogSideLength();
        if (isPlotFree(container, preferredX, preferredZ, side)) {
            return new int[]{preferredX, preferredZ};
        }
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                if (isPlotFree(container, x, z, side)) {
                    return new int[]{x, z};
                }
            }
        }
        return null;
    }
    
    private static boolean isPlotFree(ServerSubLevelContainer container, int x, int z, int side) {
        return x >= 0 && z >= 0 && x < side && z < side && container.getSubLevel(x, z) == null;
    }
    
    /**
     * @return the lowest and highest section index stored in the plot tag, or null for an empty plot.
     */
    private static int[] usedSectionRange(CompoundTag plotTag) {
        CompoundTag chunks = plotTag.getCompoundOrEmpty("chunks");
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (String chunkKey : chunks.keySet()) {
            CompoundTag sections = chunks.getCompoundOrEmpty(chunkKey).getCompoundOrEmpty("sections");
            for (String sectionKey : sections.keySet()) {
                int index;
                try {
                    index = Integer.parseInt(sectionKey);
                }
                catch (NumberFormatException exception) {
                    continue;
                }
                min = Math.min(min, index);
                max = Math.max(max, index);
            }
        }
        return min == Integer.MAX_VALUE ? null : new int[]{min, max};
    }
    
    /**
     * Moves every stored section to a new index, for a level with another minimum build height.
     */
    private static void rekeySections(CompoundTag plotTag, int sectionShift) {
        if (sectionShift == 0) {
            return;
        }
        CompoundTag chunks = plotTag.getCompoundOrEmpty("chunks");
        for (String chunkKey : chunks.keySet()) {
            CompoundTag chunk = chunks.getCompoundOrEmpty(chunkKey);
            CompoundTag sections = chunk.getCompoundOrEmpty("sections");
            CompoundTag rekeyed = new CompoundTag();
            for (String sectionKey : sections.keySet()) {
                String newKey;
                try {
                    newKey = String.valueOf(Integer.parseInt(sectionKey) + sectionShift);
                }
                catch (NumberFormatException exception) {
                    newKey = sectionKey;
                }
                rekeyed.put(newKey, sections.get(sectionKey));
            }
            chunk.put("sections", rekeyed);
        }
    }
    
    /**
     * Moves the block positions stored beside the sections, for a plot or height shift.
     */
    private static void offsetBlockCoordinates(CompoundTag plotTag, int dx, int dy, int dz) {
        CompoundTag chunks = plotTag.getCompoundOrEmpty("chunks");
        for (String chunkKey : chunks.keySet()) {
            CompoundTag chunk = chunks.getCompoundOrEmpty(chunkKey);
            offsetCoordinateList(chunk.getListOrEmpty("block_entities"), dx, dy, dz);
            offsetCoordinateList(chunk.getListOrEmpty("block_ticks"), dx, dy, dz);
            offsetCoordinateList(chunk.getListOrEmpty("fluid_ticks"), dx, dy, dz);
        }
    }
    
    private static void offsetCoordinateList(ListTag list, int dx, int dy, int dz) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            if (entry.contains("x")) {
                entry.putInt("x", entry.getIntOr("x", 0) + dx);
            }
            if (entry.contains("y")) {
                entry.putInt("y", entry.getIntOr("y", 0) + dy);
            }
            if (entry.contains("z")) {
                entry.putInt("z", entry.getIntOr("z", 0) + dz);
            }
            java.util.Optional<int[]> controller = entry.getIntArray("Controller");
            if (controller.isPresent() && controller.get().length == 3) {
                int[] values = controller.get();
                entry.putIntArray(
                    "Controller",
                    new int[]{values[0] + dx, values[1] + dy, values[2] + dz}
                );
            }
        }
    }
    
    /**
     * Rewrites the cached world bounds of the tag from its new pose, widened by the ship's size.
     */
    private static void refreshWorldBounds(CompoundTag fullTag) {
        if (!fullTag.contains("world_bounds")) {
            return;
        }
        BoundingBox3d old = SableNBTUtils.readBoundingBox(
            fullTag.getCompoundOrEmpty("world_bounds")
        );
        Pose3d pose = SableNBTUtils.readPose3d(fullTag.getCompoundOrEmpty("pose"));
        double dx = old.maxX - old.minX;
        double dy = old.maxY - old.minY;
        double dz = old.maxZ - old.minZ;
        double halfDiagonal = 0.5 * Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.0;
        Vector3d center = pose.position();
        fullTag.put("world_bounds", SableNBTUtils.writeBoundingBox(new BoundingBox3d(
            center.x - halfDiagonal, center.y - halfDiagonal, center.z - halfDiagonal,
            center.x + halfDiagonal, center.y + halfDiagonal, center.z + halfDiagonal
        )));
    }
}
