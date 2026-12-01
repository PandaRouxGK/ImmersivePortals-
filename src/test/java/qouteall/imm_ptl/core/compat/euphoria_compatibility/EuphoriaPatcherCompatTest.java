package qouteall.imm_ptl.core.compat.euphoria_compatibility;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EuphoriaPatcherCompatTest {
    @ParameterizedTest
    @CsvSource({
        "false, false, false, false",
        "true,  false, false, true",
        "false, true,  false, true",
        "false, false, true,  true",
        "true,  true,  false, true",
        "true,  false, true,  true",
        "false, true,  true,  true",
        "true,  true,  true,  true"
    })
    void suppressesDimensionRefreshOnlyDuringTemporaryPortalOrWorldSwitches(
        boolean renderingViews,
        boolean portalRendering,
        boolean worldSwitched,
        boolean expectedSuppressed
    ) {
        assertEquals(
            expectedSuppressed,
            EuphoriaPatcherCompat.shouldSuppressDimensionRefresh(renderingViews, portalRendering, worldSwitched)
        );
    }

    @Test
    void genuineDimensionChangeOnMainRenderIsNotSuppressed() {
        assertFalse(EuphoriaPatcherCompat.shouldSuppressDimensionRefresh(false, false, false));
    }

    @Test
    void runsPrePortalDimensionSyncOnlyWhenNotSuppressed() {
        int[] calls = {0};
        assertFalse(EuphoriaPatcherCompat.runDimensionSyncIfAllowed(true, false, false, () -> calls[0]++));
        assertFalse(EuphoriaPatcherCompat.runDimensionSyncIfAllowed(false, true, false, () -> calls[0]++));
        assertFalse(EuphoriaPatcherCompat.runDimensionSyncIfAllowed(false, false, true, () -> calls[0]++));
        assertEquals(0, calls[0]);

        assertTrue(EuphoriaPatcherCompat.runDimensionSyncIfAllowed(false, false, false, () -> calls[0]++));
        assertEquals(1, calls[0]);
    }
}
