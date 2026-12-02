package qouteall.imm_ptl.core.render.portalview;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalViewIrisLifecycleTest {
    @Test
    void irisPipelineLimitsAndTimeBasedIdleTimeoutAvoidRepeatRecompiles() {
        assertEquals(4, PortalViewIrisPolicy.MAX_CACHED_PIPELINES);
        assertTrue(
            PortalViewIrisPolicy.IDLE_EXPIRY_NANOS >= TimeUnit.SECONDS.toNanos(60),
            "Idle timeout must be at least 60 seconds"
        );

        long t0 = 1_000_000_000_000L;
        // Looking away for 15 seconds (or up to exact timeout) must NOT expire the pipeline
        assertFalse(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + TimeUnit.SECONDS.toNanos(15), PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
        assertFalse(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + PortalViewIrisPolicy.IDLE_EXPIRY_NANOS, PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
        // Past the idle timeout: expires cleanly
        assertTrue(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + PortalViewIrisPolicy.IDLE_EXPIRY_NANOS + 1L, PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
    }

    @Test
    void defersFirstTimeIrisCompileForPlaceholderPortalsUntilWarmupFramesShown() {
        // Brand-new Nether or End portal (usesPlaceholder=true, hasCachedPipeline=false):
        // defers during warmup frames so the placeholder animation renders immediately on screen
        for (int f = 0; f < PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES; f++) {
            assertTrue(
                PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, false, false, f),
                "Expected defer on warmup frame " + f
            );
        }
        // Once warmup frames have rendered: allow compilation
        assertFalse(
            PortalViewIrisPolicy.shouldDeferFirstIrisCompile(
                true, false, false, PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES
            )
        );
        // If another brand-new portal already compiled in this same frame: stagger to next frame
        assertTrue(
            PortalViewIrisPolicy.shouldDeferFirstIrisCompile(
                true, false, true, PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES
            )
        );

        // Already-cached portal pipeline: NEVER defers (0 ms look-back)
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, true, false, 0));
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, true, true, 0));

        // Non-placeholder portal (custom / one-way / API): NEVER defers
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(false, false, false, 0));
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(false, false, true, 0));
    }

    @Test
    void releasesOrphanedIrisTargetsWhenPipelineGenerationChanges() {
        // Initial observation (-1): do not treat as a generation change
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(-1, 0));
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(-1, 5));
        // Same generation: keep cached targets
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(4, 4));
        // Generation incremented (End swap, shader reload, pack switch): release orphaned targets immediately
        assertTrue(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(4, 5));
    }
}
