package qouteall.imm_ptl.core.mixin.common.collision;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.ducks.IEEntity;

@SuppressWarnings("resource")
@Mixin(Player.class)
public abstract class MixinPlayer_Collision {
    
    /**
     * Use the portal-aware collision box instead of the vanilla one.
     *
     * This used to be an {@code @Overwrite}; Sable also wraps this vanilla call, and an overwrite
     * removes the instruction it targets. Wrapping keeps both mods compatible.
     */
    @WrapOperation(
        method = "canPlayerFitWithinBlocksAndEntitiesWhen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean ip_replaceCollisionBox(
        Level level, Entity entity, AABB vanillaBox, Operation<Boolean> original
    ) {
        // the vanilla argument is already deflated by 1.0E-7
        AABB activeCollisionBox = ((IEEntity) entity).ip_getActiveCollisionBox(vanillaBox.inflate(1.0E-7));
        if (activeCollisionBox == null) {
            return true;
        }
        
        return original.call(level, entity, activeCollisionBox.deflate(1.0E-7));
    }
}
