package qouteall.imm_ptl.forge;

import net.minecraftforge.jarjar.metadata.Metadata;
import net.minecraftforge.jarjar.metadata.MetadataIOHandler;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import qouteall.imm_ptl.core.platform_specific.IPPlatform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForgeMetadataTest {
    private static final String WIKI_URL = "https://labs.tigxr.com/wiki/immersive-portals/";
    private static final String DISCORD_URL = "https://discord.gg/jbpVurfmjn";

    @Test
    void forgePlatformServiceProviderIsLoaded() {
        assertEquals("forge", IPPlatform.get().getLoaderName());
        assertTrue(IPPlatform.get().isForge());
    }

    @Test
    void forgeModsTomlHasAlignedLinksAndModestAttributionAndNoClothConfigRequirement() throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("META-INF/mods.toml")) {
            assertNotNull(is, "META-INF/mods.toml must exist on classpath");
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(raw.contains("yeWGuBqxcw"), "Old Discord invite must not appear in mods.toml");
            assertFalse(raw.contains("\"https://tigxr.com\""), "Dead tigxr.com link must not appear in mods.toml");

            String lower = raw.toLowerCase(Locale.ROOT);
            assertFalse(lower.contains("by tigxr labs"), "mods.toml must not contain 'by TIGXR Labs'");
            assertFalse(lower.contains("tigxr labs edition"), "mods.toml must not contain 'TIGXR Labs Edition'");

            assertTrue(raw.contains("displayURL = \"" + WIKI_URL + "\""), "displayURL must point to the canonical wiki");
            assertTrue(raw.contains("issueTrackerURL = \"" + DISCORD_URL + "\""), "issueTrackerURL must point to Discord");
            assertTrue(raw.contains("modId = \"forge\""), "mods.toml must declare forge dependency");
            assertTrue(raw.contains("modId = \"dimlib\""), "mods.toml must declare dimlib dependency");
            assertFalse(raw.contains("cloth_config"), "Forge mods.toml must NOT require cloth_config");
        }
    }

    @Test
    void forgeAccessTransformerExistsAndIncludesCriticalTargets() throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("META-INF/accesstransformer.cfg")) {
            assertNotNull(is, "META-INF/accesstransformer.cfg must exist on classpath");
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(raw.contains("public net.minecraft.server.MinecraftServer storageSource"));
            assertTrue(raw.contains("public net.minecraft.client.renderer.RenderPipelines MATRICES_PROJECTION_SNIPPET"));
            assertTrue(raw.contains("public net.minecraft.client.multiplayer.ClientChunkCache storage"));
        }
    }

    @Test
    void jarJarMetadataParsesCleanlyWithForgeMetadataIOHandler() throws IOException {
        String pathProp = System.getProperty("ip.jarjar.metadata");
        assertNotNull(pathProp, "ip.jarjar.metadata system property must be set by Gradle");
        Path metadataPath = Path.of(pathProp);
        assertTrue(Files.isRegularFile(metadataPath), "Generated metadata.json must exist at " + metadataPath);
        try (InputStream is = Files.newInputStream(metadataPath)) {
            Optional<Metadata> parsed = MetadataIOHandler.fromStream(is);
            assertTrue(parsed.isPresent(), "Forge MetadataIOHandler must parse metadata.json cleanly");
            assertEquals(1, parsed.get().jars().size(), "Forge JAR should bundle only dimlib-forge via Jar-in-Jar");
            assertEquals("dimlib-forge", parsed.get().jars().get(0).identifier().artifact());
        }
    }

    @Test
    void forgeEntrypointsHaveZeroClothConfigOrFabricOrNeoForgeReferences() throws IOException {
        String[] forgeClasses = {
            "qouteall/imm_ptl/forge/ImmersivePortalsForge",
            "qouteall/imm_ptl/forge/ImmersivePortalsForgeClient",
            "qouteall/imm_ptl/core/platform_specific/ForgeIPPlatform",
            "qouteall/dimlib/DimLibForge",
            "qouteall/dimlib/DimLibForgeClient",
            "qouteall/dimlib/platform/ForgeDimLibPlatform"
        };

        for (String cls : forgeClasses) {
            try (InputStream is = getClass().getClassLoader().getResourceAsStream(cls + ".class")) {
                assertNotNull(is, "Missing compiled class: " + cls);
                ClassNode node = new ClassNode();
                new ClassReader(is).accept(node, 0);
                for (MethodNode m : node.methods) {
                    for (AbstractInsnNode insn : m.instructions) {
                        String owner = null;
                        if (insn instanceof MethodInsnNode mi) {
                            owner = mi.owner;
                        }
                        else if (insn instanceof FieldInsnNode fi) {
                            owner = fi.owner;
                        }
                        else if (insn instanceof TypeInsnNode ti) {
                            owner = ti.desc;
                        }
                        if (owner != null) {
                            assertFalse(owner.startsWith("me/shedaniel/"), cls + " must not reference Cloth Config: " + owner);
                            assertFalse(owner.startsWith("net/fabricmc/"), cls + " must not reference Fabric: " + owner);
                            assertFalse(owner.startsWith("net/neoforged/"), cls + " must not reference NeoForge: " + owner);
                            assertFalse(owner.endsWith("IPConfigGUI"), cls + " must use IPVanillaConfigScreen, not IPConfigGUI");
                        }
                    }
                }
            }
        }
    }
}
