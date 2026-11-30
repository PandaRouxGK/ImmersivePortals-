package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.portalview.PortalViewRenderer;
import qouteall.imm_ptl.core.teleportation.ClientTeleportationManager;

@Mixin(ScreenEffectRenderer.class)
public class MixinScreenEffectRenderer {
    // Avoid rendering the in-wall suffocation overlay while colliding with a portal, teleporting, or rendering portal views.
    @Inject(
        method = "getViewBlockingState",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void ip_onGetViewBlockingState(
        Player player,
        CallbackInfoReturnable<BlockState> cir
    ) {
        if (PortalViewRenderer.isRenderingViews()
            || PortalRendering.isRendering()
            || (player != null && ((IEEntity) player).ip_getCollidingPortal() != null)
            || ClientTeleportationManager.isTeleportingFrequently()
        ) {
            cir.setReturnValue(null);
        }
    }
}
