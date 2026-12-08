package qouteall.imm_ptl.core.compat.sable;

import dev.ryanhcode.sable.api.render.SablePlotTerrainHooks;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelRenderDispatcher;
import dev.ryanhcode.sable.sublevel.render.vanilla.PlotSectionMesh;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.util.Collection;
import java.util.List;

/**
 * Draws a Sable sub-level that straddles an Immersive Portals portal in the view of the dimension
 * the portal leads into.
 * <p>
 * A sub-level stays whole in its own dimension while it crosses (see
 * {@link SableSubLevelTransit}): its blocks that went through the portal plane belong to the other
 * dimension, but the physics body is still the one of the departure level. The renderer of a view
 * (main view, portal view or nested view) only draws the sub-levels of that view's level, so the
 * part that went through would be missing from the destination view.
 * <p>
 * A {@link PlotSectionMesh.Snapshot} is a section mesh in plot coordinates plus a camera-relative
 * origin, an orientation and a scale, so the projection is the same snapshot with the portal
 * transformation applied: the section origin is moved through the portal, the portal rotation is
 * prepended to the plot orientation and the portal scaling multiplies the plot scale. The view then
 * does the rest for free:
 * <ul>
 * <li>a portal view is clipped by its oblique near plane at the portal plane, so only the part
 * past the plane is drawn;</li>
 * <li>in a main view the part that is not through yet lands behind the portal surface (which
 * writes depth in front of it) and is hidden;</li>
 * <li>the sub-level is still drawn natively in its own level's views, where the part past the
 * plane lands behind the portal surface and is hidden too.</li>
 * </ul>
 * Lighting comes from the destination level. Mirrors are skipped (nothing can pass through them).
 */
@Environment(EnvType.CLIENT)
public final class SablePortalStraddleRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("immersive_portals/sable");

    /**
     * Portals this far from the sub-level are ignored; beyond it the projected mesh is too far from
     * the camera of the view to be worth extracting.
     */
    private static final double PORTAL_RANGE = 48.0;

    private static final double MAX_PROJECTED_DISTANCE_SQR = 512.0 * 512.0;

    private static boolean disabled = false;

    private SablePortalStraddleRenderer() {
    }

    public static void init() {
        SablePlotTerrainHooks.register(SablePortalStraddleRenderer::addPlotTerrain);
    }

    private static void addPlotTerrain(
        ClientLevel viewLevel, Camera camera, float partialTick, List<PlotSectionMesh.Snapshot> terrain
    ) {
        if (disabled) {
            return;
        }
        try {
            addProjections(viewLevel, camera, partialTick, terrain);
        }
        catch (Throwable e) {
            disabled = true;
            LOGGER.error("Cross-portal sub-level rendering failed and is disabled for this session", e);
        }
    }

    private static void addProjections(
        ClientLevel viewLevel, Camera camera, float partialTick, List<PlotSectionMesh.Snapshot> terrain
    ) {
        Collection<ClientLevel> worlds;
        try {
            worlds = ClientWorldLoader.getClientWorlds();
        }
        catch (Throwable e) {
            // before the first portal view exists the secondary client worlds are not set up yet
            return;
        }
        ResourceKey<Level> viewDim = viewLevel.dimension();

        for (ClientLevel source : worlds) {
            if (source == viewLevel) {
                continue;
            }
            ClientSubLevelContainer container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(source);
            if (container == null) {
                continue;
            }
            List<ClientSubLevel> ships = container.getAllSubLevels();
            if (ships.isEmpty()) {
                continue;
            }
            for (Entity entity : source.entitiesForRendering()) {
                if (!(entity instanceof Portal portal) || portal instanceof Mirror) {
                    continue;
                }
                if (portal.isRemoved() || !portal.isPortalValid() || !portal.isInteractable()) {
                    continue;
                }
                if (portal.getDestDim() != viewDim) {
                    continue;
                }
                for (ClientSubLevel ship : ships) {
                    if (ship.isRemoved() || ship.getLevel() != source) {
                        continue;
                    }
                    if (!isStraddling(portal, ship)) {
                        continue;
                    }
                    project(portal, ship, viewLevel, camera, partialTick, terrain);
                }
            }
        }
    }

    /**
     * @return whether the sub-level has some blocks on each side of the portal plane and is within
     * reach of the portal opening (the plane is infinite, its opening is not).
     */
    private static boolean isStraddling(Portal portal, ClientSubLevel ship) {
        BoundingBox3dc box = ship.boundingBox();
        if (box == null || box.volume() <= 0) {
            return false;
        }
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            Vec3 corner = new Vec3(
                (i & 1) == 0 ? box.minX() : box.maxX(),
                (i & 2) == 0 ? box.minY() : box.maxY(),
                (i & 4) == 0 ? box.minZ() : box.maxZ()
            );
            double distance = portal.getDistanceToPlane(corner);
            min = Math.min(min, distance);
            max = Math.max(max, distance);
        }
        if (!(min < 0.0 && max > 0.0)) {
            return false;
        }
        Vec3 center = new Vec3(
            0.5 * (box.minX() + box.maxX()),
            0.5 * (box.minY() + box.maxY()),
            0.5 * (box.minZ() + box.maxZ())
        );
        double size = Math.max(
            box.maxX() - box.minX(), Math.max(box.maxY() - box.minY(), box.maxZ() - box.minZ())
        );
        return portal.getDistanceToNearestPointInPortal(center) < size + PORTAL_RANGE;
    }

    private static void project(
        Portal portal, ClientSubLevel ship, ClientLevel viewLevel, Camera camera,
        float partialTick, List<PlotSectionMesh.Snapshot> out
    ) {
        Vec3 viewCameraPos = camera.position();
        // extracted with the camera of this view: the snapshot origin is relative to it, so the
        // world position of a section is origin + camera position whatever the level of the camera
        List<PlotSectionMesh.Snapshot> base = SubLevelRenderDispatcher.get()
            .extractTerrain(List.of(ship), camera, partialTick);

        DQuaternion portalRotation = portal.getRotation();
        Quaternionf rotation = portalRotation == null
            ? new Quaternionf()
            : new Quaternionf(portalRotation.toMcQuaternion());
        float portalScale = (float) portal.getScaling();
        // light of the dimension the sub-level is drawn in
        var lighting = viewLevel.cardinalLighting();

        for (PlotSectionMesh.Snapshot snapshot : base) {
            Vec3 sectionWorld = snapshot.cameraRelativeOrigin().add(viewCameraPos);
            Vec3 projected = portal.transformPoint(sectionWorld).subtract(viewCameraPos);
            if (projected.lengthSqr() > MAX_PROJECTED_DISTANCE_SQR) {
                continue;
            }
            Quaternionf orientation = new Quaternionf(rotation).mul(snapshot.orientation());
            Vector3f scale = new Vector3f(snapshot.scale()).mul(portalScale);
            out.add(new PlotSectionMesh.Snapshot(
                snapshot.mesh(), projected, orientation, scale,
                lighting, snapshot.skyLightScale(), snapshot.extensions()
            ));
        }
    }
}
