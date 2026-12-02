package qouteall.imm_ptl.core.render.portalview;

import java.util.concurrent.TimeUnit;

/**
 * Pure lifecycle policy constants and helpers shared by {@link PortalViewRenderer} and
 * {@code IrisViewPipelines} (no Iris or Minecraft/Blaze3D static initialization so it can be
 * loaded and unit-tested directly without Iris or an OpenGL context).
 */
public final class PortalViewIrisPolicy {
    public static final int MAX_CACHED_PIPELINES = 4;
    public static final long IDLE_EXPIRY_NANOS = TimeUnit.SECONDS.toNanos(90);
    public static final int FIRST_COMPILE_WARMUP_FRAMES = 2;

    private PortalViewIrisPolicy() {}

    public static boolean isIdleExpired(long lastUsedNanos, long nowNanos, long timeoutNanos) {
        return nowNanos - lastUsedNanos > timeoutNanos;
    }

    /**
     * Whether persistent portal-view Iris {@code TextureTarget}s should be released because Iris
     * destroyed its pipelines since the last frame (e.g. shader reload, pack change, or Euphoria
     * dimension swap). Prevents full-resolution offscreen targets from staying orphaned in VRAM
     * for {@link #IDLE_EXPIRY_NANOS} after their backing camera pipelines were already destroyed.
     */
    public static boolean shouldReleaseTargetsForGenerationChange(int lastSeenGeneration, int currentGeneration) {
        return lastSeenGeneration >= 0 && currentGeneration != lastSeenGeneration;
    }

    /**
     * Decides whether to render the opaque loading placeholder for a warmup frame instead of
     * synchronously compiling a brand-new Iris camera pipeline on the very first frame a portal
     * appears (or stacking multiple first-time compilations in one frame).
     */
    public static boolean shouldDeferFirstIrisCompile(
        boolean usesPlaceholder,
        boolean hasCachedPipeline,
        boolean alreadyCompiledNewThisFrame,
        int placeholderShownFrames
    ) {
        if (hasCachedPipeline || !usesPlaceholder) {
            return false;
        }
        return placeholderShownFrames < FIRST_COMPILE_WARMUP_FRAMES || alreadyCompiledNewThisFrame;
    }
}
