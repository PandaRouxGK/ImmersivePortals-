package qouteall.imm_ptl.core.compat.voxy_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.portalview.PortalViewRenderer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runtime helpers for Voxy compatibility (loaded only when Voxy compat mixins run).
 * Uses zero compile-time Voxy types so Immersive Portals builds and runs cleanly without Voxy.
 */
@Environment(EnvType.CLIENT)
public final class VoxyCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("ImmPtlVoxyCompat");

    private static volatile boolean creatingIrisViewPipeline = false;
    private static final AtomicBoolean tickHookRegistered = new AtomicBoolean(false);
    private static LevelRenderer lastActiveRenderer = null;

    private static boolean voxyRendererMethodsResolved = false;
    private static Method voxyGetRenderSystemMethod = null;
    private static Method voxyShutdownRendererMethod = null;
    private static Method voxyCreateRendererMethod = null;

    private static boolean voxyIrisFieldsResolved = false;
    private static Field irisCapturedViewportField = null;
    private static Field irisUsedViewportField = null;

    private VoxyCompat() {}

    public static void setCreatingIrisViewPipeline(boolean creating) {
        creatingIrisViewPipeline = creating;
    }

    public static boolean shouldSuppressVoxyRender() {
        ensureTickHookRegistered();
        return PortalViewRenderer.isRenderingViews() || PortalRendering.isRendering();
    }

    public static boolean shouldSuppressVoxyPipelineBuild() {
        return creatingIrisViewPipeline
            || PortalViewRenderer.isRenderingViews()
            || PortalRendering.isRendering();
    }

    /**
     * Prevents secondary {@link ClientWorldLoader} {@link LevelRenderer} instances from each allocating
     * their own multi-GB {@code VoxyRenderSystem}. Only the player's current physical dimension's
     * {@link LevelRenderer} is allowed to hold an active {@code VoxyRenderSystem}.
     */
    public static boolean allowCreateRenderer(LevelRenderer candidate) {
        ensureTickHookRegistered();

        if (PortalViewRenderer.isRenderingViews()
            || PortalRendering.isRendering()
            || ClientWorldLoader.getIsWorldSwitched()) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        if (ClientWorldLoader.getIsInitialized() && mc.player != null && mc.player.level() != null) {
            LevelRenderer playerRenderer =
                ClientWorldLoader.WORLD_RENDERER_MAP.get(mc.player.level().dimension());
            if (playerRenderer != null && candidate != playerRenderer) {
                return false;
            }
            // Release any stale VoxyRenderSystem still held by another dimension's LevelRenderer BEFORE
            // allocating the new dimension's multi-GB VoxyRenderSystem (e.g. during a mid-frame seamless
            // portal teleportation before POST_CLIENT_TICK_EVENT runs syncActiveDimensionRenderer()).
            shutdownInactiveRenderers(candidate);
            lastActiveRenderer = candidate;
        }

        return true;
    }

    /**
     * Prevents portal view rendering or temporary world switches (e.g. a {@code LevelExtractor.allChanged()}
     * triggered during a same-dimension portal view) from tearing down the player's active
     * {@code VoxyRenderSystem}, which could not be recreated while {@link #allowCreateRenderer} blocks
     * creation during portal rendering or world switches.
     */
    public static boolean allowShutdownRenderer() {
        ensureTickHookRegistered();
        return allowShutdownRenderer(
            PortalViewRenderer.isRenderingViews(),
            PortalRendering.isRendering(),
            ClientWorldLoader.getIsWorldSwitched()
        );
    }

    static boolean allowShutdownRenderer(
        boolean renderingViews,
        boolean portalRendering,
        boolean worldSwitched
    ) {
        return !renderingViews && !portalRendering && !worldSwitched;
    }

    /**
     * Called at {@code LevelRenderer.render} return: while rendering a portal view, clear Voxy's static
     * Iris viewport state so nothing from the portal camera leaks into the subsequent main-world render.
     */
    public static void onLevelRenderReturn() {
        ensureTickHookRegistered();
        if (!PortalViewRenderer.isRenderingViews() && !PortalRendering.isRendering()) {
            return;
        }
        clearCapturedIrisViewport();
    }

    /**
     * Safe cleanup for failed portal view renders where {@code LevelRenderer.render} threw before
     * reaching its normal return hook. No-op if Voxy has not been active.
     */
    public static void clearCapturedIrisViewportIfActive() {
        if (!voxyIrisFieldsResolved) {
            return;
        }
        clearCapturedIrisViewport();
    }

    private static void ensureTickHookRegistered() {
        if (tickHookRegistered.compareAndSet(false, true)) {
            IPGlobal.POST_CLIENT_TICK_EVENT.register(VoxyCompat::syncActiveDimensionRenderer);
        }
    }

    /**
     * Keeps Voxy attached to the player's physical dimension across seamless portal teleports:
     * shuts down any stale {@code VoxyRenderSystem} left on a non-active dimension's {@link LevelRenderer},
     * and initializes Voxy on the newly entered dimension's {@link LevelRenderer}.
     */
    private static void syncActiveDimensionRenderer() {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientWorldLoader.getIsInitialized() || mc.player == null || mc.level == null) {
            lastActiveRenderer = null;
            return;
        }
        if (PortalViewRenderer.isRenderingViews()
            || PortalRendering.isRendering()
            || ClientWorldLoader.getIsWorldSwitched()) {
            return;
        }

        LevelRenderer activeRenderer =
            ClientWorldLoader.WORLD_RENDERER_MAP.get(mc.player.level().dimension());
        if (activeRenderer == null || activeRenderer != mc.levelRenderer) {
            return;
        }

        resolveVoxyRendererMethods();
        if (voxyGetRenderSystemMethod == null
            || voxyShutdownRendererMethod == null
            || voxyCreateRendererMethod == null) {
            return;
        }

        // Release VRAM held by any background portal dimension's LevelRenderer
        shutdownInactiveRenderers(activeRenderer);

        // On dimension transition, bring up Voxy on the newly active LevelRenderer (if not already present)
        if (activeRenderer != lastActiveRenderer) {
            lastActiveRenderer = activeRenderer;
            if (!hasVoxyRenderSystem(activeRenderer)) {
                invokeNoArg(voxyCreateRendererMethod, activeRenderer, "voxy$createRenderer");
            }
        }
    }

    private static void shutdownInactiveRenderers(LevelRenderer activeRenderer) {
        resolveVoxyRendererMethods();
        if (voxyGetRenderSystemMethod == null || voxyShutdownRendererMethod == null) {
            return;
        }
        enforceSingleActiveBeforeCreate(
            activeRenderer,
            ClientWorldLoader.WORLD_RENDERER_MAP.values(),
            VoxyCompat::hasVoxyRenderSystem,
            lr -> invokeNoArg(voxyShutdownRendererMethod, lr, "voxy$shutdownRenderer")
        );
    }

    /**
     * Pure helper for unit-testing single-active-renderer enforcement: shuts down every inactive
     * entry before allowing the newly active renderer to be created.
     */
    static <T> void enforceSingleActiveBeforeCreate(
        T active,
        Iterable<T> allRenderers,
        java.util.function.Predicate<T> hasSystem,
        java.util.function.Consumer<T> shutdown
    ) {
        for (T lr : allRenderers) {
            if (lr != active && hasSystem.test(lr)) {
                shutdown.accept(lr);
            }
        }
    }

    private static void resolveVoxyRendererMethods() {
        if (voxyRendererMethodsResolved) {
            return;
        }
        voxyRendererMethodsResolved = true;
        try {
            voxyGetRenderSystemMethod = LevelRenderer.class.getMethod("voxy$getRenderSystem");
            voxyShutdownRendererMethod = LevelRenderer.class.getMethod("voxy$shutdownRenderer");
            voxyCreateRendererMethod = LevelRenderer.class.getMethod("voxy$createRenderer");
        }
        catch (Throwable t) {
            LOGGER.warn("Could not resolve Voxy IVoxyRenderSystemHolder methods on LevelRenderer", t);
            voxyGetRenderSystemMethod = null;
            voxyShutdownRendererMethod = null;
            voxyCreateRendererMethod = null;
        }
    }

    private static boolean hasVoxyRenderSystem(LevelRenderer renderer) {
        if (voxyGetRenderSystemMethod == null) {
            return false;
        }
        try {
            return voxyGetRenderSystemMethod.invoke(renderer) != null;
        }
        catch (Throwable t) {
            LOGGER.warn("Failed to query voxy$getRenderSystem()", t);
            return false;
        }
    }

    private static void invokeNoArg(Method method, LevelRenderer renderer, String name) {
        try {
            method.invoke(renderer);
        }
        catch (Throwable t) {
            LOGGER.warn("Failed to invoke {} on LevelRenderer", name, t);
        }
    }

    private static void clearCapturedIrisViewport() {
        if (!voxyIrisFieldsResolved) {
            voxyIrisFieldsResolved = true;
            try {
                Class<?> irisUtil = Class.forName("me.cortex.voxy.client.core.util.IrisUtil");
                irisCapturedViewportField = irisUtil.getField("CAPTURED_VIEWPORT_PARAMETERS");
                irisUsedViewportField = irisUtil.getField("USED_IRIS_VIEWPORT");
            }
            catch (Throwable t) {
                LOGGER.debug("Voxy IrisUtil fields unavailable: {}", t.toString());
                irisCapturedViewportField = null;
                irisUsedViewportField = null;
            }
        }
        try {
            if (irisCapturedViewportField != null) {
                irisCapturedViewportField.set(null, null);
            }
            if (irisUsedViewportField != null) {
                irisUsedViewportField.setBoolean(null, false);
            }
        }
        catch (Throwable t) {
            LOGGER.debug("Failed to reset Voxy IrisUtil viewport state: {}", t.toString());
        }
    }
}
