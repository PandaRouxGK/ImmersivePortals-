package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.systems.GpuDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.portalview.DynamicRingBufferLogic;

/**
 * Tracks Blaze3D GPU frame submissions via {@link GpuDevice#presentFrame()} so
 * {@link MixinMappableRingBuffer} knows whether a slot's fence belongs to the current frame
 * or an already-presented frame.
 */
@Mixin(GpuDevice.class)
public abstract class MixinCommandEncoder {
    @Inject(method = "presentFrame", at = @At("RETURN"))
    private void ip_onSubmit(CallbackInfo ci) {
        DynamicRingBufferLogic.onGpuSubmit();
    }
}
