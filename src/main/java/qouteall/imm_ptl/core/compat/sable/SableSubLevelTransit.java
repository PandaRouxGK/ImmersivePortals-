package qouteall.imm_ptl.core.compat.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.teleportation.ServerTeleportationManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Moves Sable sand ships between dimensions when their center crosses an Immersive Portals portal.
 *
 * The ship is serialized with Sable's own format, re-allocated in a free plot of the destination
 * level and loaded there. Its pose and velocities are mapped through the portal, and every entity
 * standing on it is teleported with Immersive Portals' seamless player teleportation.
 *
 * This is a rigid hand-off (the ship is fully on one side at a time), not a physical straddle.
 */
public final class SableSubLevelTransit {
    private static final Logger LOGGER = LoggerFactory.getLogger("immersive_portals/sable");
    
    /**
     * Extra room around the portal opening used when testing whether the ship's center is inside it.
     */
    private static final double OPENING_MARGIN = 4.0;
    
    /**
     * How far around the portal the ship is considered, on top of the ship's own size.
     */
    private static final double SEARCH_MARGIN = 8.0;
    
    private static final Map<UUID, Map<UUID, Double>> LAST_PLANE_DISTANCE = new HashMap<>();
    
    private static boolean initialized = false;
    
    private SableSubLevelTransit() {
    }
    
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ServerTickEvents.END_SERVER_TICK.register(SableSubLevelTransit::tick);
        LOGGER.info("Sable sub-level portal transit enabled");
    }
    
    /**
     * Whether the entity is standing on (or locked to) a Sable sub-level.
     * Such entities must not be teleported by a portal on their own: the ship carries them.
     */
    /**
     * @return whether the chunk belongs to a Sable sub-level plot. Plot chunk packets are sent by
     * Sable's own tracking system and are not always decodable by IPC's vanilla chunk storage.
     */
    public static boolean isPlotChunk(Level level, ChunkPos pos) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        return container != null && container.inBounds(pos);
    }
    
    public static boolean isTrackingSubLevel(Entity entity) {
        return Sable.HELPER.getTrackingSubLevel(entity) != null;
    }
    
    private static void tick(MinecraftServer server) {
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
    }
    
    private static void tickShip(ServerLevel level, ServerSubLevel ship) {
        Pose3d pose = ship.logicalPose();
        Vec3 center = new Vec3(
            pose.position().x, pose.position().y, pose.position().z
        );
        
        AABB bounds = toAabb(ship.boundingBox());
        double searchRange = Math.max(
            bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize())
        ) + SEARCH_MARGIN;
        
        List<Portal> portals = IPMcHelper.getNearbyPortals(level, center, searchRange).toList();
        if (portals.isEmpty()) {
            LAST_PLANE_DISTANCE.remove(ship.getUniqueId());
            return;
        }
        
        Map<UUID, Double> distances = LAST_PLANE_DISTANCE.computeIfAbsent(
            ship.getUniqueId(), k -> new HashMap<>()
        );
        Set<UUID> seenPortals = new HashSet<>();
        
        for (Portal portal : portals) {
            if (portal.isRemoved() || !portal.isInteractable()) {
                continue;
            }
            if (portal.getDestDim().equals(level.dimension())) {
                continue;
            }
            // scaling the ship itself is out of scope; Nether portals are unscaled
            if (Math.abs(portal.getScale() - 1.0) > 1.0E-6) {
                continue;
            }
            
            double distance = portal.getDistanceToPlane(center);
            seenPortals.add(portal.getUUID());
            Double previous = distances.put(portal.getUUID(), distance);
            
            // a ship is a rigid body: it must cross in either direction (the portal facing can
            // change when the intrinsic portal is rebuilt after a reload)
            if (previous == null || !(
                (previous > 0.0 && distance <= 0.0) || (previous < 0.0 && distance >= 0.0)
            )) {
                continue;
            }
            if (!isInsideOpening(portal, center)) {
                continue;
            }
            
            if (transfer(ship, portal)) {
                LAST_PLANE_DISTANCE.remove(ship.getUniqueId());
                return;
            }
        }
        
        distances.keySet().retainAll(seenPortals);
    }
    
    private static boolean isInsideOpening(Portal portal, Vec3 center) {
        Vec3 relative = center.subtract(portal.getOriginPos());
        double alongWidth = relative.dot(portal.getAxisW());
        double alongHeight = relative.dot(portal.getAxisH());
        
        return Math.abs(alongWidth) <= portal.getWidth() * 0.5 + OPENING_MARGIN
            && Math.abs(alongHeight) <= portal.getHeight() * 0.5 + OPENING_MARGIN;
    }
    
    private static boolean transfer(ServerSubLevel ship, Portal portal) {
        if (!(ship.getLevel() instanceof ServerLevel fromLevel)) {
            return false;
        }
        if (!(portal.getDestinationWorld() instanceof ServerLevel toLevel)) {
            return false;
        }
        if (fromLevel == toLevel) {
            return false;
        }
        
        // jointed ships cannot be split: only transfer independent sub-levels for now
        if (SubLevelHelper.getLoadingDependencyChain(ship).size() > 1) {
            LOGGER.info(
                "Not transferring sub-level {} through portal {}: it is linked to other sub-levels",
                ship.getUniqueId(), portal.getUUID()
            );
            return false;
        }
        
        ServerSubLevelContainer toContainer = SubLevelContainer.getContainer(toLevel);
        if (toContainer == null) {
            return false;
        }
        
        int slotX = -1;
        int slotZ = -1;
        int side = 1 << toContainer.getLogSideLength();
        search:
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                if (toContainer.getSubLevel(x, z) == null) {
                    slotX = x;
                    slotZ = z;
                    break search;
                }
            }
        }
        if (slotX < 0) {
            LOGGER.warn("Cannot transfer sub-level {}: no free plot in {}", ship.getUniqueId(), toLevel.dimension());
            return false;
        }
        
        Pose3d sourcePose = ship.logicalPose();
        Vec3 mappedPosition = portal.transformPoint(
            new Vec3(sourcePose.position().x, sourcePose.position().y, sourcePose.position().z)
        );
        
        Quaterniond portalRotation = new Quaterniond(
            portal.getRotationD().x,
            portal.getRotationD().y,
            portal.getRotationD().z,
            portal.getRotationD().w
        );
        Quaterniond mappedOrientation = new Quaterniond(portalRotation)
            .mul(new Quaterniond(sourcePose.orientation()));
        
        Pose3d mappedPose = new Pose3d(
            new Vector3d(mappedPosition.x, mappedPosition.y, mappedPosition.z),
            mappedOrientation,
            new Vector3d(sourcePose.rotationPoint()),
            new Vector3d(1.0, 1.0, 1.0)
        );
        
        Vector3d linearVelocity = new Vector3d();
        Vector3d angularVelocity = new Vector3d();
        RigidBodyHandle handle = RigidBodyHandle.of(ship);
        if (handle != null) {
            handle.getLinearVelocity(linearVelocity).rotate(portalRotation);
            handle.getAngularVelocity(angularVelocity).rotate(portalRotation);
        }
        
        SubLevelData data = SubLevelSerializer.toData(ship, List.of());
        CompoundTag plotTag = data.fullTag().getCompoundOrEmpty("plot");
        
        ServerSubLevel moved;
        try {
            moved = (ServerSubLevel) toContainer.allocateSubLevel(
                ship.getUniqueId(), slotX, slotZ, mappedPose
            );
        }
        catch (IllegalArgumentException exception) {
            LOGGER.warn(
                "Cannot allocate sub-level {} in {}: {}",
                ship.getUniqueId(), toLevel.dimension(), exception.getMessage()
            );
            return false;
        }
        
        ServerLevelPlot movedPlot = moved.getPlot();
        try {
            movedPlot.load(plotTag);
        }
        catch (RuntimeException exception) {
            LOGGER.error("Cannot load sub-level {} in {}", ship.getUniqueId(), toLevel.dimension(), exception);
            toContainer.removeSubLevel(moved, SubLevelRemovalReason.REMOVED);
            return false;
        }
        
        if (movedPlot.getBoundingBox() == null || movedPlot.getBoundingBox().volume() <= 0) {
            LOGGER.warn("Sub-level {} has an empty plot after transfer", ship.getUniqueId());
            toContainer.removeSubLevel(moved, SubLevelRemovalReason.REMOVED);
            return false;
        }
        
        moved.logicalPose().set(mappedPose);
        toContainer.physicsSystem().getPipeline().teleport(
            moved, mappedPose.position(), mappedPose.orientation()
        );
        moved.updateLastPose();
        toContainer.physicsSystem().getPipeline().addLinearAndAngularVelocity(
            moved, linearVelocity, angularVelocity
        );
        
        if (ship.getName() != null) {
            moved.setName(ship.getName());
        }
        if (ship.getUserDataTag() != null) {
            moved.setUserDataTag(ship.getUserDataTag());
        }
        
        moved.updateBoundingBox();
        moved.forceUpdateGlobalBounds();
        
        // move the entities standing on the ship before deleting the source plot
        AABB cargoBounds = toAabb(ship.boundingBox()).inflate(0.75);
        List<Entity> cargo = new java.util.ArrayList<>(fromLevel.getEntitiesOfClass(
            Entity.class,
            cargoBounds,
            entity -> !(entity instanceof Portal)
                && !entity.isRemoved()
                && entity.getBoundingBox().minY >= cargoBounds.minY - 0.5
        ));
        
        // A player who tracks the ship rides it even if the fast-moving hull has just slipped out
        // of the loose cargo box; never leave them behind in the departure dimension.
        for (ServerPlayer player : fromLevel.players()) {
            if (Sable.HELPER.getTrackingSubLevel(player) == ship && !cargo.contains(player)) {
                cargo.add(player);
            }
        }
        
        for (Entity entity : cargo) {
            if (entity instanceof ServerPlayer player) {
                Vec3 mappedEye = portal.transformPoint(player.getEyePosition());
                ServerTeleportationManager.of(fromLevel.getServer()).teleportPlayer(
                    player, toLevel.dimension(), mappedEye
                );
            }
            else {
                Vec3 mappedFeet = portal.transformPoint(entity.position());
                ServerTeleportationManager.teleportEntityGeneral(entity, mappedFeet, toLevel);
            }
        }
        
        SubLevelContainer fromContainer = SubLevelContainer.getContainer(fromLevel);
        if (fromContainer != null) {
            fromContainer.removeSubLevel(ship, SubLevelRemovalReason.REMOVED);
        }
        
        LOGGER.info(
            "Transferred sub-level {} from {} to {} ({} entities)",
            ship.getUniqueId(), fromLevel.dimension().identifier(), toLevel.dimension().identifier(),
            cargo.size()
        );
        
        return true;
    }
    
    private static AABB toAabb(BoundingBox3dc box) {
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }
}
