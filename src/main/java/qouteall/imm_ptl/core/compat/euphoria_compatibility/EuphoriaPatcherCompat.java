package qouteall.imm_ptl.core.compat.euphoria_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.portalview.PortalViewRenderer;

import java.lang.reflect.Method;

/**
 * Runtime helpers for Euphoria Patcher compatibility.
 * Uses zero compile-time Euphoria Patcher types so Immersive Portals builds and runs cleanly without it.
 * <p>
 * Euphoria Patcher swaps Iris' active {@code ShaderPack} and calls {@code PipelineManager.destroyPipeline()}
 * whenever it observes {@code Minecraft.level} changing dimension in {@code PipelineManager.preparePipeline()}.
 * During Immersive Portals portal view rendering (and remote world ticking / packet redirection),
 * {@link ClientWorldLoader#withSwitchedWorld} temporarily switches {@code Minecraft.level} to the destination
 * dimension and restores it afterwards. Suppressing Euphoria Patcher's dimension refresh during those temporary
 * switches prevents a per-frame Iris/Sodium/Voxy destroy-and-rebuild ping-pong loop, while still allowing
 * genuine dimension changes (including seamless portal teleportation) to refresh normally on the main world render.
 */
@Environment(EnvType.CLIENT)
public final class EuphoriaPatcherCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("ImmPtlEuphoriaCompat");

    private static boolean refreshMethodResolved = false;
    private static Method beforePreparePipelineMethod = null;

    private EuphoriaPatcherCompat() {}

    public static boolean shouldSuppressDimensionRefresh() {
        return shouldSuppressDimensionRefresh(
            PortalViewRenderer.isRenderingViews(),
            PortalRendering.isRendering(),
            ClientWorldLoader.getIsWorldSwitched()
        );
    }

    static boolean shouldSuppressDimensionRefresh(
        boolean renderingViews,
        boolean portalRendering,
        boolean worldSwitched
    ) {
        return renderingViews || portalRendering || worldSwitched;
    }

    /**
     * Triggers Euphoria Patcher's fast-path dimension check before {@link PortalViewRenderer} builds
     * camera pipelines for the current frame. On a genuine seamless dimension transition, this swaps
     * Iris' {@code ShaderPack} and destroys old pipelines once upfront rather than letting portal view
     * rendering compile a reverse-portal camera pipeline against the previous dimension's pack only for
     * main {@code LevelRenderer.render} to destroy and recompile it milliseconds later.
     * <p>
     * On normal same-dimension frames, {@code DimensionShaderRefresh.beforePreparePipeline()} performs a
     * single reference check on {@code Minecraft.level} and returns immediately. No-op when Euphoria Patcher
     * is not loaded or while suppressed.
     */
    public static void syncDimensionBeforePortalViews() {
        runDimensionSyncIfAllowed(
            PortalViewRenderer.isRenderingViews(),
            PortalRendering.isRendering(),
            ClientWorldLoader.getIsWorldSwitched(),
            () -> {
                Method method = resolveBeforePreparePipelineMethod();
                if (method == null) {
                    return;
                }
                try {
                    method.invoke(null);
                }
                catch (Throwable t) {
                    LOGGER.debug(
                        "Failed to invoke EuphoriaPatcher DimensionShaderRefresh.beforePreparePipeline()", t
                    );
                }
            }
        );
    }

    static boolean runDimensionSyncIfAllowed(
        boolean renderingViews,
        boolean portalRendering,
        boolean worldSwitched,
        Runnable syncAction
    ) {
        if (shouldSuppressDimensionRefresh(renderingViews, portalRendering, worldSwitched)) {
            return false;
        }
        syncAction.run();
        return true;
    }

    private static Method resolveBeforePreparePipelineMethod() {
        if (refreshMethodResolved) {
            return beforePreparePipelineMethod;
        }
        refreshMethodResolved = true;
        try {
            Class<?> cls = Class.forName(
                "com.euphoriapatches.euphoria_patcher.integration.iris.DimensionShaderRefresh"
            );
            beforePreparePipelineMethod = cls.getMethod("beforePreparePipeline");
        }
        catch (ClassNotFoundException ignored) {
            beforePreparePipelineMethod = null;
        }
        catch (Throwable t) {
            LOGGER.debug("Could not resolve EuphoriaPatcher DimensionShaderRefresh.beforePreparePipeline()", t);
            beforePreparePipelineMethod = null;
        }
        return beforePreparePipelineMethod;
    }
}
