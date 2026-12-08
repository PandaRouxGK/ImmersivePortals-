package qouteall.imm_ptl.core.render.portalview;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import qouteall.imm_ptl.core.render.portalview.PortalViewIrisPolicy.DimensionPipelinePool;
import qouteall.imm_ptl.core.render.portalview.PortalViewIrisPolicy.DimensionPipelinePool.Slot;
import qouteall.imm_ptl.core.render.portalview.PortalViewIrisPolicy.ShaderViewPlan;

import java.io.InputStream;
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

    @Test
    void shaderViewPlanKeepsPortalsBeyondBudgetAsFallbacksWithoutDroppingThem() {
        // Normal shader budget (2 live views): slots 0..1 live, slots 2+ fallback (never dropped/hollow)
        assertFalse(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(0, 2));
        assertFalse(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(1, 2));
        assertTrue(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(2, 2));
        assertTrue(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(7, 2));

        // Reduced shader budget (1 live view): slot 0 live, slots 1+ fallback
        assertFalse(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(0, 1));
        assertTrue(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(1, 1));
        assertTrue(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(2, 1));

        // Zero budget: every portal falls back
        assertTrue(PortalViewIrisPolicy.shouldUseShaderFallbackForSlot(0, 0));

        List<String> fiveVisible = List.of("portal-1", "portal-2", "portal-3", "portal-4", "portal-5");
        ShaderViewPlan<String> normalPlan = PortalViewIrisPolicy.planShaderViews(fiveVisible, 2);
        assertEquals(List.of("portal-1", "portal-2"), normalPlan.livePortals());
        assertEquals(List.of("portal-3", "portal-4", "portal-5"), normalPlan.fallbackPortals());
        assertEquals(fiveVisible.size(), normalPlan.livePortals().size() + normalPlan.fallbackPortals().size());

        ShaderViewPlan<String> reducedPlan = PortalViewIrisPolicy.planShaderViews(fiveVisible, 1);
        assertEquals(List.of("portal-1"), reducedPlan.livePortals());
        assertEquals(List.of("portal-2", "portal-3", "portal-4", "portal-5"), reducedPlan.fallbackPortals());

        ShaderViewPlan<String> twoVisible = PortalViewIrisPolicy.planShaderViews(List.of("portal-1", "portal-2"), 2);
        assertEquals(List.of("portal-1", "portal-2"), twoVisible.livePortals());
        assertTrue(twoVisible.fallbackPortals().isEmpty());
    }

    @Test
    void nestedIrisFallbackViewsCollectAndDrawPostFinalPassInsteadOfInsideFrameGraph() {
        // Depth 1 -> 2 inside an Iris view collects nested portals as zero-VRAM placeholder fallbacks
        assertTrue(PortalViewIrisPolicy.shouldCollectNestedIrisFallbackViews(true, 1, 2));
        assertFalse(PortalViewIrisPolicy.shouldCollectNestedIrisFallbackViews(true, 2, 2));
        assertFalse(PortalViewIrisPolicy.shouldCollectNestedIrisFallbackViews(true, 1, 1));
        assertFalse(PortalViewIrisPolicy.shouldCollectNestedIrisFallbackViews(false, 1, 2));

        // MixinLevelRenderer_Portal.ip_addPortalViewPass activation:
        // - Main view without shaders: runs inside LevelRenderer frame graph
        assertTrue(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(false, false, true, false, false));
        // - Main view with shaders & renderLevel hooks: deferred to onAfterMainLevelRender (after Iris final pass)
        assertFalse(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(false, true, true, false, false));
        // - Main view with shaders when renderLevel hooks unavailable: fallback to frame graph
        assertTrue(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(false, true, false, false, false));
        // - Non-Iris nested destination: runs inside destination frame graph iff nested views exist
        assertTrue(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(true, false, true, true, false));
        assertFalse(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(true, false, true, false, false));
        // - Iris destination view: NEVER inside frame graph (Iris finalizeLevelRendering() would overwrite it!)
        assertFalse(PortalViewIrisPolicy.shouldAddLevelRendererViewPass(true, true, true, true, true));

        // Post-render draw into Iris view TextureTarget activates after successful destRenderer.render(...)
        assertTrue(PortalViewIrisPolicy.shouldDrawPostRenderIrisNestedViews(true, true, true));
        assertFalse(PortalViewIrisPolicy.shouldDrawPostRenderIrisNestedViews(true, false, true));
        assertFalse(PortalViewIrisPolicy.shouldDrawPostRenderIrisNestedViews(true, true, false));
        assertFalse(PortalViewIrisPolicy.shouldDrawPostRenderIrisNestedViews(false, true, true));
    }

    @Test
    void portalViewRendererBytecodeHasNoEagerMinecraftFieldAndWiresShaderFallbackAndNestedIrisPolicies() throws Exception {
        ClassNode node;
        try (InputStream in = PortalViewIrisLifecycleTest.class.getClassLoader().getResourceAsStream(
            "qouteall/imm_ptl/core/render/portalview/PortalViewRenderer.class"
        )) {
            assertNotNull(in, "Compiled PortalViewRenderer.class not found");
            node = new ClassNode();
            new ClassReader(in).accept(node, 0);
        }

        // Item 2: no static Minecraft field and no Minecraft.getInstance() in <clinit>
        for (FieldNode f : node.fields) {
            assertFalse(
                "Lnet/minecraft/client/Minecraft;".equals(f.desc),
                "PortalViewRenderer must not hold a static Minecraft field: " + f.name
            );
        }

        boolean callsSlotFallback = false;
        boolean callsCollectNestedIris = false;
        boolean callsPostRenderIrisNested = false;
        boolean callsViewPassPolicy = false;

        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode mi) {
                    if ("<clinit>".equals(m.name)) {
                        assertFalse(
                            "net/minecraft/client/Minecraft".equals(mi.owner) && "getInstance".equals(mi.name),
                            "PortalViewRenderer.<clinit> must not eagerly call Minecraft.getInstance()"
                        );
                    }
                    if ("qouteall/imm_ptl/core/render/portalview/PortalViewIrisPolicy".equals(mi.owner)) {
                        if ("shouldUseShaderFallbackForSlot".equals(mi.name)) {
                            callsSlotFallback = true;
                        }
                        else if ("shouldCollectNestedIrisFallbackViews".equals(mi.name)) {
                            callsCollectNestedIris = true;
                        }
                        else if ("shouldDrawPostRenderIrisNestedViews".equals(mi.name)) {
                            callsPostRenderIrisNested = true;
                        }
                        else if ("shouldAddLevelRendererViewPass".equals(mi.name)) {
                            callsViewPassPolicy = true;
                        }
                    }
                }
            }
        }

        assertTrue(callsSlotFallback, "PortalViewRenderer must route 3rd+ shader portals via shouldUseShaderFallbackForSlot");
        assertTrue(callsCollectNestedIris, "PortalViewRenderer must collect nested Iris fallback portals");
        assertTrue(callsPostRenderIrisNested, "PortalViewRenderer must draw nested Iris fallback panes after final pass");
        assertTrue(callsViewPassPolicy, "PortalViewRenderer.shouldAddViewPass must delegate to shouldAddLevelRendererViewPass");
    }
}
