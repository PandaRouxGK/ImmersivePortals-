package qouteall.imm_ptl.core.compat;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface.WorldSettingsSnapshot;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface.WorldSettingsTracker;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalCompatMixinsTest {
    @Test
    void skipsAllChangedOnlyWhenSpecificExtractorMatchesCompleteWorldRenderingSettings() {
        Object overworldExtractor = new Object();
        Object netherExtractor = new Object();
        Object stateIdsA = new Object();
        Object stateIdsB = new Object();
        Object typeIdsA = new Object();
        Object typeIdsB = new Object();
        Object emptyTypeIds = new Object();
        Object irisFormat = new Object();
        Object compactFormat = new Object();

        WorldSettingsSnapshot vanilla = new WorldSettingsSnapshot(
            null, emptyTypeIds, compactFormat, 1.0f, false, false, false
        );
        WorldSettingsSnapshot packA = new WorldSettingsSnapshot(
            stateIdsA, typeIdsA, irisFormat, 0.8f, false, true, false
        );
        WorldSettingsSnapshot packB = new WorldSettingsSnapshot(
            stateIdsB, typeIdsB, irisFormat, 0.8f, false, true, false
        );

        WorldSettingsTracker tracker = new WorldSettingsTracker();

        // Main world render: never skip even when already synced
        tracker.recordSynced(overworldExtractor, packA);
        assertFalse(tracker.shouldSkipPortalViewAllChanged(false, overworldExtractor, packA));

        // Unknown / unsynced extractor: must not skip
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packA));

        // Incomplete material maps: must not skip
        WorldSettingsSnapshot incompleteA = new WorldSettingsSnapshot(
            null, typeIdsA, irisFormat, 0.8f, false, true, false
        );
        WorldSettingsSnapshot incompleteB = new WorldSettingsSnapshot(
            stateIdsA, null, irisFormat, 0.8f, false, true, false
        );
        tracker.recordSynced(netherExtractor, incompleteA);
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, incompleteA));
        tracker.recordSynced(netherExtractor, incompleteB);
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, incompleteB));

        // Same-dimension portal or synced secondary dimension with identical settings: skip
        tracker.recordSynced(netherExtractor, packA);
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, overworldExtractor, packA));
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packA));

        // Scenario A: Shaders OFF -> ON or Pack A -> Pack B while looking away from portal.
        // Overworld reloads to Pack B first, updating global WorldRenderingSettings, while Nether
        // is still synced to Vanilla / Pack A: Nether MUST NOT skip allChanged().
        tracker.recordSynced(overworldExtractor, packB);
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, overworldExtractor, packB));
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packB));

        // After Nether reloads once for Pack B, subsequent portal views (e.g. after expiry) skip
        tracker.recordSynced(netherExtractor, packB);
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packB));

        // Unload/clear resets tracking for that extractor only
        tracker.clearExtractor(netherExtractor);
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packB));
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, overworldExtractor, packB));

        // Shaders OFF -> ON transition: Nether created under Vanilla must not skip under Pack A
        tracker.recordSynced(netherExtractor, vanilla);
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packA));
    }

    @Test
    void doesNotSkipWhenNonMaterialWorldRenderingSettingsChange() {
        Object extractor = new Object();
        Object stateIds = new Object();
        Object typeIds = new Object();
        Object formatA = new Object();
        Object formatB = new Object();

        WorldSettingsSnapshot base = new WorldSettingsSnapshot(
            stateIds, typeIds, formatA, 0.8f, false, true, false
        );
        WorldSettingsTracker tracker = new WorldSettingsTracker();
        tracker.recordSynced(extractor, base);
        assertTrue(tracker.shouldSkipPortalViewAllChanged(true, extractor, base));

        // Every one of the 5 non-material reload-triggering settings must invalidate the skip
        assertFalse(tracker.shouldSkipPortalViewAllChanged(
            true, extractor, new WorldSettingsSnapshot(stateIds, typeIds, formatB, 0.8f, false, true, false)
        ));
        assertFalse(tracker.shouldSkipPortalViewAllChanged(
            true, extractor, new WorldSettingsSnapshot(stateIds, typeIds, formatA, 0.5f, false, true, false)
        ));
        assertFalse(tracker.shouldSkipPortalViewAllChanged(
            true, extractor, new WorldSettingsSnapshot(stateIds, typeIds, formatA, 0.8f, true, true, false)
        ));
        assertFalse(tracker.shouldSkipPortalViewAllChanged(
            true, extractor, new WorldSettingsSnapshot(stateIds, typeIds, formatA, 0.8f, false, false, false)
        ));
        assertFalse(tracker.shouldSkipPortalViewAllChanged(
            true, extractor, new WorldSettingsSnapshot(stateIds, typeIds, formatA, 0.8f, false, true, true)
        ));
    }

    @Test
    void detectsPreExtractResyncWhenShadersAreDisabledAndReenabled() {
        Object overworldExtractor = new Object();
        Object netherExtractor = new Object();
        Object stateIdsA = new Object();
        Object typeIdsA = new Object();
        Object emptyTypeIds = new Object();
        Object irisFormat = new Object();
        Object compactFormat = new Object();

        WorldSettingsSnapshot packA = new WorldSettingsSnapshot(
            stateIdsA, typeIdsA, irisFormat, 0.8f, false, true, false
        );
        // Pack A right after IrisRenderingPipeline.<init> before beginLevelRendering sets blockTypeIds
        WorldSettingsSnapshot packAPreBegin = new WorldSettingsSnapshot(
            stateIdsA, emptyTypeIds, irisFormat, 0.8f, false, true, false
        );
        // VanillaRenderingPipeline resets vertexFormat/blockTypeIds/AO/flags but leaves blockStateIds non-null
        WorldSettingsSnapshot vanillaAfterPackA = new WorldSettingsSnapshot(
            stateIdsA, emptyTypeIds, compactFormat, 1.0f, false, false, false
        );

        WorldSettingsTracker tracker = new WorldSettingsTracker();
        tracker.recordSynced(overworldExtractor, packA);
        tracker.recordSynced(netherExtractor, packA);

        // User disables shaders: Overworld reloads to vanilla, Nether is still on Iris extended vertex format
        tracker.recordSynced(overworldExtractor, vanillaAfterPackA);
        assertFalse(tracker.needsPreExtractResync(false, overworldExtractor, vanillaAfterPackA));
        assertTrue(tracker.needsPreExtractResync(false, netherExtractor, vanillaAfterPackA));

        // After Nether resyncs once to vanilla, no further resync is needed
        tracker.recordSynced(netherExtractor, vanillaAfterPackA);
        assertFalse(tracker.needsPreExtractResync(false, netherExtractor, vanillaAfterPackA));

        // User re-enables Pack A: Overworld reloads to packAPreBegin (irisFormat), Nether is still on COMPACT.
        // Before Nether's extract() runs, Nether MUST resync vertexFormat so Sodium's GlBufferArena (stride 36)
        // does not receive stale COMPACT (stride 20) chunk uploads and throw IllegalArgumentException in GpuBuffer.slice.
        tracker.recordSynced(overworldExtractor, packAPreBegin);
        assertFalse(tracker.needsPreExtractResync(true, overworldExtractor, packAPreBegin));
        assertTrue(tracker.needsPreExtractResync(true, netherExtractor, packAPreBegin));

        // Even after a portal view populates blockTypeIds (packA), Overworld already has matching irisFormat,
        // so pre-extract does NOT trigger a redundant reload on Overworld before beginLevelRendering runs.
        assertFalse(tracker.needsPreExtractResync(true, overworldExtractor, packA));

        // User re-enables Pack A: Nether (still on COMPACT before resync) also MUST NOT skip allChanged()
        assertFalse(tracker.shouldSkipPortalViewAllChanged(true, netherExtractor, packA));
    }

    @Test
    void matchesEuphoriaDimensionShaderRefreshBytecodeContract() {
        ClassNode empty = new ClassNode();
        assertFalse(IPCompatMixinPlugin.matchesEuphoriaDimensionShaderRefresh(empty));

        ClassNode wrongDesc = new ClassNode();
        wrongDesc.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "beforePreparePipeline", "(Ljava/lang/String;)V", null, null));
        assertFalse(IPCompatMixinPlugin.matchesEuphoriaDimensionShaderRefresh(wrongDesc));

        for (String methodName : List.of("beforePreparePipeline", "onSetLevelReturn", "processPending")) {
            ClassNode single = new ClassNode();
            single.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, methodName, "()V", null, null));
            assertTrue(IPCompatMixinPlugin.matchesEuphoriaDimensionShaderRefresh(single), "Expected match for " + methodName);
        }
    }

    @Test
    void matchesIrisRenderingPipelineAllChangedContract() {
        ClassNode noMethod = new ClassNode();
        assertFalse(IPCompatMixinPlugin.matchesIrisRenderingPipeline(noMethod));

        ClassNode zeroCalls = new ClassNode();
        zeroCalls.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "beginLevelRendering", "()V", null, null));
        assertFalse(IPCompatMixinPlugin.matchesIrisRenderingPipeline(zeroCalls));

        ClassNode oneCall = new ClassNode();
        MethodNode m1 = new MethodNode(Opcodes.ACC_PUBLIC, "beginLevelRendering", "()V", null, null);
        m1.instructions.add(new MethodInsnNode(
            Opcodes.INVOKEVIRTUAL,
            "net/minecraft/client/renderer/extract/LevelExtractor",
            "allChanged",
            "()V",
            false
        ));
        oneCall.methods.add(m1);
        assertTrue(IPCompatMixinPlugin.matchesIrisRenderingPipeline(oneCall));

        ClassNode twoCalls = new ClassNode();
        MethodNode m2 = new MethodNode(Opcodes.ACC_PUBLIC, "beginLevelRendering", "()V", null, null);
        m2.instructions.add(new MethodInsnNode(
            Opcodes.INVOKEVIRTUAL,
            "net/minecraft/client/renderer/extract/LevelExtractor",
            "allChanged",
            "()V",
            false
        ));
        m2.instructions.add(new MethodInsnNode(
            Opcodes.INVOKEVIRTUAL,
            "net/minecraft/client/renderer/extract/LevelExtractor",
            "allChanged",
            "()V",
            false
        ));
        twoCalls.methods.add(m2);
        assertFalse(IPCompatMixinPlugin.matchesIrisRenderingPipeline(twoCalls));
    }

    @Test
    void matchesIrisLevelExtractorAndSoundPhysicsContracts() {
        ClassNode partialExtractor = new ClassNode();
        partialExtractor.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, "allChanged", "()V", null, null));
        assertFalse(IPCompatMixinPlugin.matchesIrisLevelExtractor(partialExtractor));

        partialExtractor.methods.add(new MethodNode(
            Opcodes.ACC_PUBLIC,
            "setLevel",
            "(Lnet/minecraft/client/multiplayer/ClientLevel;)V",
            null,
            null
        ));
        assertFalse(IPCompatMixinPlugin.matchesIrisLevelExtractor(partialExtractor));

        partialExtractor.methods.add(new MethodNode(
            Opcodes.ACC_PUBLIC,
            "extract",
            "(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V",
            null,
            null
        ));
        assertTrue(IPCompatMixinPlugin.matchesIrisLevelExtractor(partialExtractor));

        ClassNode emptySoundPhysics = new ClassNode();
        assertFalse(IPCompatMixinPlugin.matchesSoundPhysicsLevelAccessUtils(emptySoundPhysics));

        ClassNode validSoundPhysics = new ClassNode();
        MethodNode proxyMethod = new MethodNode(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            "getClientLevelProxy",
            "(Lnet/minecraft/client/Minecraft;)Lcom/sonicether/soundphysics/world/ClientLevelProxy;",
            null,
            null
        );
        proxyMethod.instructions.add(new FieldInsnNode(
            Opcodes.GETFIELD,
            "net/minecraft/client/Minecraft",
            "level",
            "Lnet/minecraft/client/multiplayer/ClientLevel;"
        ));
        validSoundPhysics.methods.add(proxyMethod);
        assertTrue(IPCompatMixinPlugin.matchesSoundPhysicsLevelAccessUtils(validSoundPhysics));

        ClassNode partialFwa = new ClassNode();
        assertFalse(IPCompatMixinPlugin.matchesFancyWorldAnimationsClient(partialFwa));
        partialFwa.fields.add(new FieldNode(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
            "animations",
            "Lfr/madu59/fwa/Animations;",
            null,
            null
        ));
        partialFwa.methods.add(new MethodNode(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            "onBlockUpdate",
            "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;"
                + "Lnet/minecraft/world/level/block/state/BlockState;Z)V",
            null,
            null
        ));
        assertFalse(IPCompatMixinPlugin.matchesFancyWorldAnimationsClient(partialFwa));
        partialFwa.methods.add(new MethodNode(
            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            "render",
            "(Lfr/madu59/fwa/rendering/AnimationRenderingContext;)V",
            null,
            null
        ));
        assertTrue(IPCompatMixinPlugin.matchesFancyWorldAnimationsClient(partialFwa));
    }

    @Test
    void irisPipelineManagerMixinRunsAheadOfDefaultPriorityMixins() throws IOException {
        ClassNode node = readClassNode("qouteall/imm_ptl/core/compat/mixin/iris/MixinIrisPipelineManager.class");
        Map<String, Object> mixinAnn = getAnnotationValues(node.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
        assertNotNull(mixinAnn, "@Mixin annotation missing");
        Integer priority = (Integer) mixinAnn.get("priority");
        assertNotNull(priority, "Explicit @Mixin priority must be set");
        assertTrue(priority < 1000, "MixinIrisPipelineManager priority must be < 1000, got " + priority);

        MethodNode cameraMethod = findMethod(node, "ip_cameraPipeline");
        assertNotNull(cameraMethod, "ip_cameraPipeline method missing");
        Map<String, Object> injectAnn = getAnnotationValues(
            cameraMethod.visibleAnnotations, "Lorg/spongepowered/asm/mixin/injection/Inject;"
        );
        assertNotNull(injectAnn, "@Inject annotation missing on ip_cameraPipeline");
        assertEquals(List.of("preparePipeline"), injectAnn.get("method"));
        assertEquals(Boolean.TRUE, injectAnn.get("cancellable"));
        assertEquals(0, injectAnn.get("require"));
        Integer order = (Integer) injectAnn.get("order");
        assertNotNull(order, "Explicit @Inject order must be set");
        assertTrue(order < 1000, "ip_cameraPipeline @Inject order must be < 1000, got " + order);
    }

    @Test
    void compatMixinsAreRegisteredInMixinConfigWithExpectedTargets() throws IOException {
        String json;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("imm_ptl_compat.mixins.json")) {
            assertNotNull(in, "imm_ptl_compat.mixins.json not found on classpath");
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(json.contains("\"iris.MixinIrisPipelineManager\""));
        assertTrue(json.contains("\"iris.MixinIrisRenderingPipeline\""));
        assertTrue(json.contains("\"iris.MixinIrisLevelExtractor\""));
        assertTrue(json.contains("\"euphoria.MixinEuphoriaDimensionShaderRefresh\""));
        assertTrue(json.contains("\"fwa.MixinFancyWorldAnimationsClient\""));
        assertTrue(json.contains("\"soundphysics.MixinSoundPhysicsLevelAccessUtils\""));
        assertTrue(json.contains("\"voxy.MixinVoxyLevelRenderer\""));

        ClassNode euphoriaMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/euphoria/MixinEuphoriaDimensionShaderRefresh.class"
        );
        assertNotNull(getAnnotationValues(euphoriaMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;"));
        Map<String, Object> euphoriaTarget = getAnnotationValues(
            euphoriaMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;"
        );
        assertEquals(
            List.of("com.euphoriapatches.euphoria_patcher.integration.iris.DimensionShaderRefresh"),
            euphoriaTarget.get("targets")
        );

        ClassNode fwaMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/fwa/MixinFancyWorldAnimationsClient.class"
        );
        assertNotNull(getAnnotationValues(fwaMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;"));
        Map<String, Object> fwaTarget = getAnnotationValues(
            fwaMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;"
        );
        assertEquals(
            List.of("fr.madu59.fwa.FancyWorldAnimationsClient"),
            fwaTarget.get("targets")
        );
        assertNotNull(findMethod(fwaMixin, "ip_guardOnBlockUpdate"));
        assertNotNull(findMethod(fwaMixin, "ip_guardRender"));

        ClassNode soundPhysicsMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/soundphysics/MixinSoundPhysicsLevelAccessUtils.class"
        );
        assertNotNull(getAnnotationValues(soundPhysicsMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;"));
        Map<String, Object> soundPhysicsTarget = getAnnotationValues(
            soundPhysicsMixin.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;"
        );
        assertEquals(
            List.of("com.sonicether.soundphysics.utils.LevelAccessUtils"),
            soundPhysicsTarget.get("targets")
        );
        assertNotNull(findMethod(soundPhysicsMixin, "ip_usePlayerPhysicalLevel"));

        ClassNode voxyMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/voxy/MixinVoxyLevelRenderer.class"
        );
        assertNotNull(findMethod(voxyMixin, "ip_preventShutdownDuringPortalView"));

        ClassNode irisPipelineMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/iris/MixinIrisRenderingPipeline.class"
        );
        assertNotNull(findMethod(irisPipelineMixin, "ip_skipRedundantAllChangedInPortalView"));

        ClassNode irisExtractorMixin = readClassNode(
            "qouteall/imm_ptl/core/compat/mixin/iris/MixinIrisLevelExtractor.class"
        );
        assertNotNull(findMethod(irisExtractorMixin, "ip_syncSettingsBeforeExtract"));
        assertNotNull(findMethod(irisExtractorMixin, "ip_recordIrisSettingsAfterAllChanged"));
        assertNotNull(findMethod(irisExtractorMixin, "ip_recordIrisSettingsAfterSetLevel"));
    }

    private static ClassNode readClassNode(String resourcePath) throws IOException {
        try (InputStream in = PortalCompatMixinsTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Compiled class not found: " + resourcePath);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static MethodNode findMethod(ClassNode node, String name) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return null;
    }

    private static Map<String, Object> getAnnotationValues(List<AnnotationNode> annotations, String desc) {
        if (annotations == null) {
            return null;
        }
        for (AnnotationNode ann : annotations) {
            if (ann.desc.equals(desc)) {
                Map<String, Object> map = new HashMap<>();
                if (ann.values != null) {
                    for (int i = 0; i + 1 < ann.values.size(); i += 2) {
                        map.put((String) ann.values.get(i), ann.values.get(i + 1));
                    }
                }
                return map;
            }
        }
        return null;
    }
}
