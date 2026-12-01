package qouteall.imm_ptl.core.compat.voxy_compatibility;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
