package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Runtime helpers for Sodium compatibility.
 * Uses zero compile-time Sodium types so Immersive Portals builds and runs cleanly without Sodium.
 * <p>
 * When {@code ClientWorldLoader.createSecondaryClientWorld()} calls {@code LevelExtractor.setLevel(newWorld)},
 * vanilla {@code setLevel} invokes {@code allChanged()} (setting {@code shouldInvalidateCompiledGeometry = true})
 * and Sodium's {@code LevelExtractorMixin} TAIL immediately calls {@code SodiumWorldRenderer.setLevel(newWorld)},
 * which runs {@code initRenderer()} and starts Sodium's chunk worker threads. On the very next {@code extract()},
 * vanilla sees {@code shouldInvalidateCompiledGeometry == true} and calls {@code invalidateCompiledGeometry()},
 * causing Sodium's {@code LevelRendererMixin} to call {@code SodiumWorldRenderer.reload()} — immediately stopping
 * and restarting all worker threads for a brand-new world that was just initialized.
 * <p>
 * This helper tracks newly created secondary {@code SodiumWorldRenderer} instances so that one redundant
 * post-{@code setLevel} {@code reload()} is skipped (while still letting {@code invalidateCompiledGeometry()}
 * initialize {@code IgnoringSectionRenderDispatcher}/{@code IgnoringViewArea}, and still clearing the skip if
 * any explicit {@code LevelExtractor.allChanged()} occurs after world creation).
 */
@Environment(EnvType.CLIENT)
public final class SodiumCompat {
    private static final Set<Object> SKIP_INITIAL_RELOAD =
        Collections.newSetFromMap(new WeakHashMap<>());

    private SodiumCompat() {}

    public static void onSetLevel(
        @Nullable Object sodiumWorldRenderer,
        boolean hasLevel,
        boolean creatingSecondaryClientWorld
    ) {
        if (sodiumWorldRenderer == null) {
            return;
        }
        if (hasLevel && creatingSecondaryClientWorld) {
            SKIP_INITIAL_RELOAD.add(sodiumWorldRenderer);
        }
        else {
            SKIP_INITIAL_RELOAD.remove(sodiumWorldRenderer);
        }
    }

    public static boolean consumeSkipInitialReload(@Nullable Object sodiumWorldRenderer) {
        return sodiumWorldRenderer != null && SKIP_INITIAL_RELOAD.remove(sodiumWorldRenderer);
    }

    public static void onExplicitAllChanged(
        @Nullable Object sodiumWorldRenderer,
        boolean creatingSecondaryClientWorld
    ) {
        if (sodiumWorldRenderer != null && !creatingSecondaryClientWorld) {
            SKIP_INITIAL_RELOAD.remove(sodiumWorldRenderer);
        }
    }

    static void clearForTesting() {
        SKIP_INITIAL_RELOAD.clear();
    }
}
