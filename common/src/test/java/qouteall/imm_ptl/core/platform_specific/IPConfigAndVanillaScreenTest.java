package qouteall.imm_ptl.core.platform_specific;

import me.shedaniel.autoconfig.annotation.ConfigEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import qouteall.imm_ptl.core.IPGlobal;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IPConfigAndVanillaScreenTest {

    @Test
    void jsonRoundTripPreservesAllEditedFieldsAndClampsBounds(@TempDir Path tempDir) {
        Path configFile = tempDir.resolve("immersive_portals.json");

        IPConfig initial = IPConfig.loadConfig(configFile);
        assertTrue(Files.isRegularFile(configFile), "loadConfig should create default JSON when missing");

        initial.maxPortalLayer = 8;
        initial.shaderPortalResolutionScale = 75;
        initial.reducedPortalRendering = true;
        initial.pureMirror = true;
        initial.netherPortalMode = IPGlobal.NetherPortalMode.vanilla;
        initial.endPortalMode = IPGlobal.EndPortalMode.toObsidianPlatform;
        initial.indirectLoadingRadiusCap = 12;
        initial.regularPortalLengthLimit = 48;
        initial.scaleLimit = 64;
        initial.portalWandUsableOnSurvivalMode = true;
        initial.saveToPath(configFile);

        IPConfig reloaded = IPConfig.loadConfig(configFile);
        assertEquals(8, reloaded.maxPortalLayer);
        assertEquals(75, reloaded.shaderPortalResolutionScale);
        assertTrue(reloaded.reducedPortalRendering);
        assertTrue(reloaded.pureMirror);
        assertEquals(IPGlobal.NetherPortalMode.vanilla, reloaded.netherPortalMode);
        assertEquals(IPGlobal.EndPortalMode.toObsidianPlatform, reloaded.endPortalMode);
        assertEquals(12, reloaded.indirectLoadingRadiusCap);
        assertEquals(48, reloaded.regularPortalLengthLimit);
        assertEquals(64, reloaded.scaleLimit);
        assertTrue(reloaded.portalWandUsableOnSurvivalMode);

        // Verify bounds clamping in onConfigChanged()
        reloaded.maxPortalLayer = 99;
        reloaded.shaderPortalResolutionScale = 5;
        reloaded.indirectLoadingRadiusCap = 100;
        reloaded.scaleLimit = 1;
        reloaded.onConfigChanged();
        assertEquals(10, reloaded.maxPortalLayer);
        assertEquals(25, reloaded.shaderPortalResolutionScale);
        assertEquals(32, reloaded.indirectLoadingRadiusCap);
        assertEquals(4, reloaded.scaleLimit);
    }

    @Test
    void vanillaConfigScreenOptionsExactlyMatchNonExcludedIPConfigFields() {
        Set<String> expectedClient = new LinkedHashSet<>();
        Set<String> expectedCommon = new LinkedHashSet<>();

        for (Field f : IPConfig.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            if (f.isAnnotationPresent(ConfigEntry.Gui.Excluded.class)) {
                continue;
            }
            ConfigEntry.Category cat = f.getAnnotation(ConfigEntry.Category.class);
            if (cat != null && "client".equals(cat.value())) {
                expectedClient.add(f.getName());
            }
            else {
                expectedCommon.add(f.getName());
            }
        }

        assertEquals(
            expectedClient,
            new LinkedHashSet<>(IPVanillaConfigScreen.VISIBLE_CLIENT_OPTIONS),
            "Vanilla config screen client options must match non-excluded client IPConfig fields"
        );
        assertEquals(
            expectedCommon,
            new LinkedHashSet<>(IPVanillaConfigScreen.VISIBLE_COMMON_OPTIONS),
            "Vanilla config screen common options must match non-excluded common IPConfig fields"
        );

        // Dead options remain excluded from vanilla config screen
        List<String> allVisible = new java.util.ArrayList<>();
        allVisible.addAll(IPVanillaConfigScreen.VISIBLE_CLIENT_OPTIONS);
        allVisible.addAll(IPVanillaConfigScreen.VISIBLE_COMMON_OPTIONS);
        assertFalse(allVisible.contains("lagAttackProof"));
        assertFalse(allVisible.contains("renderYourselfInPortal"));
        assertFalse(allVisible.contains("compatibilityRenderMode"));
        assertFalse(allVisible.contains("portalsChangeGravityByDefault"));
        assertTrue(allVisible.contains("reducedPortalRendering"));
    }

    @Test
    void runtimeCoreClassesHaveZeroClothConfigBytecodeReferences() throws IOException {
        String[] runtimeClasses = {
            "qouteall/imm_ptl/core/platform_specific/IPConfig",
            "qouteall/imm_ptl/core/platform_specific/IPVanillaConfigScreen",
            "qouteall/imm_ptl/core/IPGlobal",
            "qouteall/imm_ptl/core/IPModMain",
            "qouteall/imm_ptl/core/render/ShaderCodeTransformation"
        };

        for (String cls : runtimeClasses) {
            ClassNode node = readClassNode(cls);
            for (String iface : node.interfaces) {
                assertFalse(
                    iface.startsWith("me/shedaniel/"),
                    cls + " must not implement Cloth/AutoConfig interface " + iface
                );
            }
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode mi) {
                        assertFalse(
                            mi.owner.startsWith("me/shedaniel/"),
                            cls + "." + m.name + " must not call Cloth/AutoConfig method " + mi.owner + "." + mi.name
                        );
                    }
                    else if (insn instanceof FieldInsnNode fi) {
                        assertFalse(
                            fi.owner.startsWith("me/shedaniel/"),
                            cls + "." + m.name + " must not access Cloth/AutoConfig field " + fi.owner + "." + fi.name
                        );
                    }
                    else if (insn instanceof TypeInsnNode ti) {
                        assertFalse(
                            ti.desc.startsWith("me/shedaniel/"),
                            cls + "." + m.name + " must not reference Cloth/AutoConfig type " + ti.desc
                        );
                    }
                }
            }
        }
    }

    private static ClassNode readClassNode(String internalName) throws IOException {
        try (InputStream is = IPConfigAndVanillaScreenTest.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
            assertNotNull(is, "Could not locate class resource " + internalName);
            ClassReader reader = new ClassReader(is);
            ClassNode node = new ClassNode();
            reader.accept(node, 0);
            return node;
        }
    }
}
