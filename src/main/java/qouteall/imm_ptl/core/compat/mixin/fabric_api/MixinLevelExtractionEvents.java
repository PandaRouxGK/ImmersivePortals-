package qouteall.imm_ptl.core.compat.mixin.fabric_api;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Create's schematic renderer assumes that {@link LevelExtractionContext#levelState()} is non-null.
 * Immersive Portals renders portal views through a synthetic level extraction that has no level
 * state, which made Create throw a NullPointerException every frame and left the portal view black.
 * Skip only Create's listener in that case; the other listeners still run normally.
 */
@Mixin(LevelExtractionEvents.class)
public class MixinLevelExtractionEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger("immersive_portals/level_extraction");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    
    @Redirect(
        method = "lambda$static$3",
        at = @At(
            value = "INVOKE",
            target = "Lnet/fabricmc/fabric/api/client/rendering/v1/level/LevelExtractionEvents$EndExtraction;endExtraction(Lnet/fabricmc/fabric/api/client/rendering/v1/level/LevelExtractionContext;)V"
        )
    )
    private static void ip_skipCreateWithoutLevelState(
        LevelExtractionEvents.EndExtraction listener,
        LevelExtractionContext context
    ) {
        if (context.levelState() == null) {
            // Portal views extract a synthetic level that has no level state. Some mod listeners
            // (Create's schematic renderer among them) dereference it and would throw every frame.
            try {
                listener.endExtraction(context);
            }
            catch (Throwable throwable) {
                if (WARNED.add(listener.getClass().getName())) {
                    LOGGER.warn(
                        "Skipping level extraction listener {} in a portal view: {}",
                        listener.getClass().getName(), throwable.toString()
                    );
                }
            }
            return;
        }
        
        listener.endExtraction(context);
    }
}
