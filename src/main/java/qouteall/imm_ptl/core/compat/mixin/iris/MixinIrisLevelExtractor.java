package qouteall.imm_ptl.core.compat.mixin.iris;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.iris_portal_view.IrisViewPipelines;

/**
 * Records the Iris {@code WorldRenderingSettings} snapshot whenever a {@link LevelExtractor} completes
 * {@code setLevel(nonNull)} or {@code allChanged()} (the two entry points where Sodium constructs its
 * {@code RenderSectionManager} from {@code WorldRenderingSettings.INSTANCE}).
 * Optional, applied only when Iris is loaded and verified by {@code IPCompatMixinPlugin}.
 */
@Mixin(LevelExtractor.class)
public class MixinIrisLevelExtractor {
    @Inject(method = "allChanged", at = @At("TAIL"), require = 0)
    private void ip_recordIrisSettingsAfterAllChanged(CallbackInfo ci) {
        IrisViewPipelines.onLevelExtractorSynced((LevelExtractor) (Object) this);
    }

    @Inject(method = "setLevel", at = @At("TAIL"), require = 0)
    private void ip_recordIrisSettingsAfterSetLevel(@Nullable ClientLevel level, CallbackInfo ci) {
        LevelExtractor self = (LevelExtractor) (Object) this;
        if (level != null) {
            IrisViewPipelines.onLevelExtractorSynced(self);
        }
        else {
            IrisViewPipelines.onLevelExtractorCleared(self);
        }
    }
}
