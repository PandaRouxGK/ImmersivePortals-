package qouteall.imm_ptl.core.compat.mixin.iris;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.iris_portal_view.IrisViewPipelines;

/**
 * Tracks the Iris {@code WorldRenderingSettings} snapshot for each {@link LevelRenderer}:
 * <ul>
 *   <li>Records the snapshot whenever {@code setLevel(nonNull)} or {@code allChanged()} completes.</li>
 *   <li>At the start of {@code update(Camera)} / {@code extractLevel(...)}, triggers a one-time
 *       {@code allChanged()} before Sodium's {@code setupTerrain()} / {@code GlBufferArena} upload if
 *       this renderer holds a stale {@code ChunkVertexType} or stale Iris-only chunk settings.</li>
 * </ul>
 * Optional, applied only when Iris is loaded and verified by {@code IPCompatMixinPlugin}.
 */
@Mixin(LevelRenderer.class)
public class MixinIrisLevelExtractor {
    @Inject(method = "update", at = @At("HEAD"), require = 0)
    private void ip_syncSettingsBeforeUpdate(Camera camera, CallbackInfo ci) {
        IrisViewPipelines.syncExtractorBeforeExtract((LevelRenderer) (Object) this);
    }

    @Inject(method = "extractLevel", at = @At("HEAD"), require = 0)
    private void ip_syncSettingsBeforeExtract(
        DeltaTracker deltaTracker, Camera camera, float partialTick, CallbackInfo ci
    ) {
        IrisViewPipelines.syncExtractorBeforeExtract((LevelRenderer) (Object) this);
    }

    @Inject(method = "allChanged", at = @At("TAIL"), require = 0)
    private void ip_recordIrisSettingsAfterAllChanged(CallbackInfo ci) {
        IrisViewPipelines.onLevelExtractorSynced((LevelRenderer) (Object) this);
    }

    @Inject(method = "setLevel", at = @At("TAIL"), require = 0)
    private void ip_recordIrisSettingsAfterSetLevel(@Nullable ClientLevel level, CallbackInfo ci) {
        LevelRenderer self = (LevelRenderer) (Object) this;
        if (level != null) {
            IrisViewPipelines.onLevelExtractorSynced(self);
        }
        else {
            IrisViewPipelines.onLevelExtractorCleared(self);
        }
    }
}
