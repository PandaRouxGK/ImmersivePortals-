package qouteall.imm_ptl.core.mixin.common.collision;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.q_misc_util.my_util.CountDownInt;

/**
 * Cross-portal collision when Sable is present.
 *
 * Sable replaces the {@code move} to {@code collide} call with its own redirect (to add sub-level
 * collision) and then calls {@code Entity.collide} itself. Injecting at the head of {@code collide}
 * keeps both behaviours: Sable handles ships, this handles portal blocks on the other side.
 */
@Mixin(Entity.class)
public abstract class MixinEntity_CollidePortal {
    @Unique
    private static final Logger IP_LOGGER = LoggerFactory.getLogger("immersive_portals");
    
    @Unique
    private static final CountDownInt IP_LOG_COUNTER = new CountDownInt(20);
    
    @Inject(
        method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void ip_handlePortalCollision(Vec3 attemptedMove, CallbackInfoReturnable<Vec3> cir) {
        Entity entity = (Entity) (Object) this;
        
        if (!IPGlobal.enableServerCollision && !entity.level().isClientSide()) {
            cir.setReturnValue(entity instanceof Player ? attemptedMove : Vec3.ZERO);
            return;
        }
        
        if (attemptedMove.lengthSqr() > 60 * 60) {
            if (IP_LOG_COUNTER.tryDecrement()) {
                IP_LOGGER.error(
                    "[ImmPtl] Skipping collision calculation because entity moves too fast {} {} {}",
                    entity, attemptedMove, entity.level().getGameTime(),
                    new Throwable()
                );
            }
            cir.setReturnValue(Vec3.ZERO);
            return;
        }
        
        PortalCollisionHandler handler = ((IEEntity) entity).ip_getPortalCollisionHandler();
        if (!IPGlobal.crossPortalCollision
            || handler == null
            || !handler.hasCollisionEntry()
        ) {
            return;
        }
        
        Vec3 result = handler.handleCollision(entity, attemptedMove);
        
        if (result.lengthSqr() > 20 * 20) {
            if (IP_LOG_COUNTER.tryDecrement()) {
                IP_LOGGER.error(
                    "[ImmPtl] cross portal collision result too large {} {} {}",
                    entity, attemptedMove, result
                );
            }
            result = Vec3.ZERO;
        }
        
        cir.setReturnValue(result);
    }
}
