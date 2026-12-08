package qouteall.imm_ptl.core.mixin.common.collision;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.q_misc_util.my_util.CountDownInt;

/**
 * Adds cross-portal collision to the vanilla movement step.
 *
 * This mixin is disabled when Sable is loaded: Sable redirects the same call to add sub-level
 * collision, and two redirects cannot target the same instruction. With Sable present the same
 * logic runs from {@link MixinEntity_CollidePortal}, inside {@code Entity.collide}, which Sable
 * calls itself.
 */
@Mixin(Entity.class)
public abstract class MixinEntity_MoveCollision {
    @Unique
    private static final Logger IP_LOGGER = LoggerFactory.getLogger("immersive_portals");
    
    @Unique
    private static final CountDownInt IP_LOG_COUNTER = new CountDownInt(20);
    
    @Shadow
    protected abstract Vec3 collide(Vec3 vec3d_1);
    
    @Redirect(
        method = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 ip_redirectHandleCollisions(Entity entity, Vec3 attemptedMove) {
        if (!IPGlobal.enableServerCollision) {
            if (!entity.level().isClientSide()) {
                if (entity instanceof Player) {
                    return attemptedMove;
                }
                else {
                    return Vec3.ZERO;
                }
            }
        }
        
        if (attemptedMove.lengthSqr() > 60 * 60) {
            // avoid loading too many chunks in collision calculation and lag the server
            if (IP_LOG_COUNTER.tryDecrement()) {
                IP_LOGGER.error(
                    "[ImmPtl] Skipping collision calculation because entity moves too fast {} {} {}",
                    entity, attemptedMove, entity.level().getGameTime(),
                    new Throwable()
                );
            }
            
            return Vec3.ZERO;
        }
        
        PortalCollisionHandler handler = ((IEEntity) entity).ip_getPortalCollisionHandler();
        if (!IPGlobal.crossPortalCollision
            || handler == null
            || !handler.hasCollisionEntry()
        ) {
            return collide(attemptedMove);
        }
        
        Vec3 result = handler.handleCollision(entity, attemptedMove);
        
        if (result.lengthSqr() > 20 * 20) {
            if (IP_LOG_COUNTER.tryDecrement()) {
                IP_LOGGER.error(
                    "[ImmPtl] cross portal collision result too large {} {} {}",
                    this, attemptedMove, result
                );
            }
            return Vec3.ZERO;
        }
        
        return result;
    }
}
