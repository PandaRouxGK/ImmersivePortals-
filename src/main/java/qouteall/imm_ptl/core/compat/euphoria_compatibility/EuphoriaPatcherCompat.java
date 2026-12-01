package qouteall.imm_ptl.core.compat.euphoria_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.portalview.PortalViewRenderer;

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
}
