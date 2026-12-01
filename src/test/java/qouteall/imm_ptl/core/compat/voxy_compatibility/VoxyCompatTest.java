package qouteall.imm_ptl.core.compat.voxy_compatibility;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoxyCompatTest {
    @ParameterizedTest
    @CsvSource({
        "false, false, false, true",
        "true,  false, false, false",
        "false, true,  false, false",
        "false, false, true,  false",
        "true,  true,  false, false",
        "true,  false, true,  false",
        "false, true,  true,  false",
        "true,  true,  true,  false"
    })
    void blocksShutdownDuringPortalRenderingOrTemporaryWorldSwitch(
        boolean renderingViews,
        boolean portalRendering,
        boolean worldSwitched,
        boolean expectedAllowed
    ) {
        assertEquals(
            expectedAllowed,
            VoxyCompat.allowShutdownRenderer(renderingViews, portalRendering, worldSwitched)
        );
    }

    @Test
    void shutsDownAllInactiveRenderersBeforeAllowingNewRendererCreation() {
        String overworld = "overworld";
        String nether = "the_nether";
        String end = "the_end";

        Map<String, Boolean> hasVoxy = new HashMap<>();
        hasVoxy.put(overworld, true);
        hasVoxy.put(nether, false);
        hasVoxy.put(end, true);

        List<String> shutDownOrder = new ArrayList<>();

        VoxyCompat.enforceSingleActiveBeforeCreate(
            nether,
            List.of(overworld, nether, end),
            r -> Boolean.TRUE.equals(hasVoxy.get(r)),
            r -> {
                shutDownOrder.add(r);
                hasVoxy.put(r, false);
            }
        );

        assertEquals(List.of(overworld, end), shutDownOrder);
        assertFalse(hasVoxy.get(overworld));
        assertFalse(hasVoxy.get(end));

        // Never shuts down the newly active renderer itself
        hasVoxy.put(nether, true);
        shutDownOrder.clear();
        VoxyCompat.enforceSingleActiveBeforeCreate(
            nether,
            List.of(overworld, nether, end),
            r -> Boolean.TRUE.equals(hasVoxy.get(r)),
            r -> {
                shutDownOrder.add(r);
                hasVoxy.put(r, false);
            }
        );
        assertTrue(shutDownOrder.isEmpty());
        assertTrue(hasVoxy.get(nether));
    }
}
