package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.iris_portal_view.IrisViewPipelines;

/**
 * Prevents newly created portal-view {@link IrisRenderingPipeline} instances from triggering a redundant
 * {@link LevelExtractor#allChanged()} on their first {@code beginLevelRendering()} when that exact
 * {@link LevelExtractor} was already initialized or reloaded with identical {@code WorldRenderingSettings}.
 * <p>
 * Unlike checking only global material-map references, per-{@link LevelExtractor} tracking ensures a
 * secondary portal dimension still reloads once after enabling shaders, switching packs, or changing
 * AO/directional-shading/vertex-format settings while avoiding redundant Sodium worker restarts and Voxy
 * teardowns on normal portal view creation or 200-frame pipeline expiry. Optional, see
 * {@code IPCompatMixinPlugin}.
 */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public class MixinIrisRenderingPipeline {
    @WrapOperation(
        method = "beginLevelRendering",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;allChanged()V"
        )
    )
    private void ip_skipRedundantAllChangedInPortalView(
        LevelExtractor instance,
        Operation<Void> original
    ) {
        if (IrisViewPipelines.shouldSkipPortalViewAllChanged(instance)) {
            return;
        }
        original.call(instance);
        IrisViewPipelines.onBeginLevelRenderingAllChanged(instance);
    }
}
