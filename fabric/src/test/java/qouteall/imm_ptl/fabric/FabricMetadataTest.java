package qouteall.imm_ptl.fabric;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import qouteall.imm_ptl.core.platform_specific.IPPlatform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class FabricMetadataTest {
    private static final String WIKI_URL = "https://labs.tigxr.com/wiki/immersive-portals/";
    private static final String DISCORD_URL = "https://discord.gg/jbpVurfmjn";

    @Test
    void fabricPlatformServiceProviderIsLoaded() {
        assertEquals("fabric", IPPlatform.get().getLoaderName());
        assertFalse(IPPlatform.get().isForge());
    }

    @Test
    void fabricModJsonHasAlignedLinksAndModestAttribution() throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("fabric.mod.json")) {
            assertNotNull(is, "fabric.mod.json must exist on classpath");
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(raw.contains("yeWGuBqxcw"), "Old Discord invite must not appear in fabric.mod.json");
            assertFalse(raw.contains("\"https://tigxr.com\""), "Dead tigxr.com link must not appear in fabric.mod.json");

            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            String description = root.get("description").getAsString().toLowerCase(Locale.ROOT);
            assertFalse(description.contains("by tigxr labs"), "Description must not contain 'by TIGXR Labs'");
            assertFalse(description.contains("tigxr labs edition"), "Description must not contain 'TIGXR Labs Edition'");

            JsonObject contact = root.getAsJsonObject("contact");
            assertEquals(WIKI_URL, contact.get("homepage").getAsString());
            assertEquals(DISCORD_URL, contact.get("issues").getAsString());

            String modmenuDiscord = root.getAsJsonObject("custom")
                .getAsJsonObject("modmenu")
                .getAsJsonObject("links")
                .get("modmenu.discord")
                .getAsString();
            assertEquals(DISCORD_URL, modmenuDiscord);
        }
    }
}
