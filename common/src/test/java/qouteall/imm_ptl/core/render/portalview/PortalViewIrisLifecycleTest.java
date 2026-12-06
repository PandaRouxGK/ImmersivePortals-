package qouteall.imm_ptl.core.render.portalview;

import org.junit.jupiter.api.Test;
import qouteall.imm_ptl.core.render.portalview.PortalViewIrisPolicy.DimensionPipelinePool;
import qouteall.imm_ptl.core.render.portalview.PortalViewIrisPolicy.DimensionPipelinePool.Slot;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalViewIrisLifecycleTest {
    @Test
    void irisPipelineLimitsAndTimeBasedIdleTimeoutAvoidRepeatRecompiles() {
        assertEquals(6, PortalViewIrisPolicy.MAX_CACHED_PIPELINES);
        assertTrue(
            PortalViewIrisPolicy.IDLE_EXPIRY_NANOS >= TimeUnit.SECONDS.toNanos(60),
            "Idle timeout must be at least 60 seconds"
        );

        long t0 = 1_000_000_000_000L;
        assertFalse(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + TimeUnit.SECONDS.toNanos(15), PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
        assertFalse(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + PortalViewIrisPolicy.IDLE_EXPIRY_NANOS, PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
        assertTrue(PortalViewIrisPolicy.isIdleExpired(
            t0, t0 + PortalViewIrisPolicy.IDLE_EXPIRY_NANOS + 1L, PortalViewIrisPolicy.IDLE_EXPIRY_NANOS
        ));
    }

    @Test
    void defersFirstTimeIrisCompileForPlaceholderPortalsUntilWarmupFramesShown() {
        for (int f = 0; f < PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES; f++) {
            assertTrue(
                PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, false, false, f),
                "Expected defer on warmup frame " + f
            );
        }
        assertFalse(
            PortalViewIrisPolicy.shouldDeferFirstIrisCompile(
                true, false, false, PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES
            )
        );
        assertTrue(
            PortalViewIrisPolicy.shouldDeferFirstIrisCompile(
                true, false, true, PortalViewIrisPolicy.FIRST_COMPILE_WARMUP_FRAMES
            )
        );

        // Warm reusable pipeline (exact UUID or idle same-dimension pool hit): NEVER defers
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, true, false, 0));
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(true, true, true, 0));

        // Non-placeholder portal (custom / one-way / API): NEVER defers
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(false, false, false, 0));
        assertFalse(PortalViewIrisPolicy.shouldDeferFirstIrisCompile(false, false, true, 0));
    }

    @Test
    void releasesOrphanedIrisTargetsWhenPipelineGenerationChanges() {
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(-1, 0));
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(-1, 5));
        assertFalse(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(4, 4));
        assertTrue(PortalViewIrisPolicy.shouldReleaseTargetsForGenerationChange(4, 5));
    }

    @Test
    void dimensionPoolReusesIdleSameDimensionSlotAcrossFacesAndSeparatesSameFrameViews() {
        DimensionPipelinePool<String, String> pool = new DimensionPipelinePool<>(6);
        UUID faceA = UUID.randomUUID();
        UUID faceB = UUID.randomUUID();
        UUID faceC = UUID.randomUUID();
        long t = 10_000_000_000L;

        // Frame 1: faceA compiles nether-0
        assertNull(pool.findReusable(faceA, "minecraft:the_nether", 1L));
        Slot<String, String> nether0 = new Slot<>("minecraft:the_nether", "pipe-n0", "target-n0", faceA, 1L, t);
        pool.add(nether0);

        // Frame 2: same faceA gets exact match, NOT reassigned (preserves TAA/camera history)
        Slot<String, String> hitA = pool.findReusable(faceA, "minecraft:the_nether", 2L);
        assertSame(nether0, hitA);
        assertFalse(pool.markUsed(hitA, faceA, 2L, t + 1));

        // Frame 3: player walks around to faceB (different UUID, same dimension) -> reuses nether-0!
        Slot<String, String> hitB = pool.findReusable(faceB, "minecraft:the_nether", 3L);
        assertSame(nether0, hitB);
        assertTrue(pool.markUsed(hitB, faceB, 3L, t + 2), "Reassignment to a new portal UUID must trigger temporal reset");

        // Same Frame 3: second Nether portal faceC visible simultaneously -> nether-0 already used on frame 3!
        assertNull(pool.findReusable(faceC, "minecraft:the_nether", 3L));
        Slot<String, String> nether1 = new Slot<>("minecraft:the_nether", "pipe-n1", "target-n1", faceC, 3L, t + 3);
        pool.add(nether1);
        assertEquals(2, pool.countForDimension("minecraft:the_nether"));

        // Frame 4: both faceB and faceC visible -> each keeps its own exact-UUID slot
        assertSame(nether0, pool.findReusable(faceB, "minecraft:the_nether", 4L));
        assertFalse(pool.markUsed(nether0, faceB, 4L, t + 4));
        assertSame(nether1, pool.findReusable(faceC, "minecraft:the_nether", 4L));
        assertFalse(pool.markUsed(nether1, faceC, 4L, t + 5));
    }

    @Test
    void sessionWarmRetentionKeepsOnePipelinePerDimensionAndExpiresOnlyExtras() {
        DimensionPipelinePool<String, String> pool = new DimensionPipelinePool<>(6);
        long t0 = 1_000_000_000_000L;
        long timeout = PortalViewIrisPolicy.IDLE_EXPIRY_NANOS;

        Slot<String, String> ow = new Slot<>("minecraft:overworld", "p-ow", "t-ow", UUID.randomUUID(), 1L, t0);
        Slot<String, String> n0 = new Slot<>("minecraft:the_nether", "p-n0", "t-n0", UUID.randomUUID(), 1L, t0);
        Slot<String, String> n1 = new Slot<>("minecraft:the_nether", "p-n1", "t-n1", UUID.randomUUID(), 1L, t0 + 10);
        Slot<String, String> end = new Slot<>("minecraft:the_end", "p-end", "t-end", UUID.randomUUID(), 1L, t0);
        pool.add(ow);
        pool.add(n0);
        pool.add(n1);
        pool.add(end);

        // 10 hours later: ONLY the extra Nether slot expires; 1 warm slot per dimension stays for the whole session
        long tenHoursLater = t0 + TimeUnit.HOURS.toNanos(10);
        List<Slot<String, String>> expired = pool.removeExpiredExtras(tenHoursLater, timeout);
        assertEquals(1, expired.size());
        assertSame(n0, expired.get(0));
        assertEquals(3, pool.size());
        assertEquals(1, pool.countForDimension("minecraft:overworld"));
        assertEquals(1, pool.countForDimension("minecraft:the_nether"));
        assertEquals(1, pool.countForDimension("minecraft:the_end"));

        // Further ticks still retain all 3 warm per-dimension slots
        assertTrue(pool.removeExpiredExtras(tenHoursLater + timeout * 2, timeout).isEmpty());
        assertEquals(3, pool.size());

        // Dynamic dimension removal removes only that dimension; clear removes everything
        List<Slot<String, String>> removedEnd = pool.removeDimension("minecraft:the_end");
        assertEquals(1, removedEnd.size());
        assertSame(end, removedEnd.get(0));
        assertEquals(2, pool.size());

        List<Slot<String, String>> cleared = pool.removeAllInactive();
        assertEquals(2, cleared.size());
        assertTrue(pool.isEmpty());
    }

    @Test
    void evictionPrefersDuplicateDimensionSlotsAndNeverEvictsCurrentFrameSlots() {
        DimensionPipelinePool<String, String> pool = new DimensionPipelinePool<>(3);
        long t0 = 100L;

        // 1 Overworld (oldest overall) + 2 Nether (newer, duplicate)
        Slot<String, String> ow = new Slot<>("minecraft:overworld", "p-ow", "t-ow", UUID.randomUUID(), 1L, t0);
        Slot<String, String> n0 = new Slot<>("minecraft:the_nether", "p-n0", "t-n0", UUID.randomUUID(), 2L, t0 + 1);
        Slot<String, String> n1 = new Slot<>("minecraft:the_nether", "p-n1", "t-n1", UUID.randomUUID(), 5L, t0 + 2);
        pool.add(ow);
        pool.add(n0);
        pool.add(n1);

        // Incoming End portal on frame 5: must evict duplicate Nether slot n0 (NOT sole Overworld slot ow, NOT frame-5 n1)
        Slot<String, String> victim = pool.evictIfNeeded("minecraft:the_end", 5L);
        assertSame(n0, victim);
        assertEquals(1, pool.countForDimension("minecraft:overworld"));
        assertEquals(1, pool.countForDimension("minecraft:the_nether"));
    }

    @Test
    void scaledDimensionClampsPercentageAndPreservesFullSizeAt100() {
        assertEquals(2560, PortalViewIrisPolicy.scaledDimension(2560, 100));
        assertEquals(1440, PortalViewIrisPolicy.scaledDimension(1440, 100));
        assertEquals(2560, PortalViewIrisPolicy.scaledDimension(2560, 150));
        assertEquals(1280, PortalViewIrisPolicy.scaledDimension(2560, 50));
        assertEquals(1920, PortalViewIrisPolicy.scaledDimension(2560, 75));
        assertEquals(640, PortalViewIrisPolicy.scaledDimension(2560, 10));
        assertEquals(1, PortalViewIrisPolicy.scaledDimension(1, 25));
    }

    @Test
    void shaderStateToggleResetsViewResourcesEvenWithoutGenerationBump() {
        // Steady-state vanilla (OFF -> OFF) or steady shaders (ON -> ON): no reset
        assertFalse(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(false, false, false, false, false));
        assertFalse(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(true, true, false, false, true));

        // Mid-session shader toggle ON -> OFF: MUST reset even if generationChanged == false and irisResourcesAllocated == false
        assertTrue(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(true, false, false, false, false));
        // Mid-session shader toggle OFF -> ON: MUST reset pooled vanilla targets
        assertTrue(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(false, true, false, false, false));
        // Generation change or pending release or leftover Iris allocations while OFF
        assertTrue(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(true, true, true, false, false));
        assertTrue(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(false, false, false, true, false));
        assertTrue(PortalViewIrisPolicy.shouldResetViewResourcesForShaderTransition(false, false, false, false, true));
    }

    @Test
    void restoresMainRendererOnlyWhenPortalViewTouchedIt() {
        assertFalse(PortalViewIrisPolicy.shouldRestoreMainRendererAfterViews(false, true));
        assertFalse(PortalViewIrisPolicy.shouldRestoreMainRendererAfterViews(true, false));
        assertTrue(PortalViewIrisPolicy.shouldRestoreMainRendererAfterViews(true, true));
    }
}
