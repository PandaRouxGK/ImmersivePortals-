package qouteall.imm_ptl.core.mixin.common.mc_util;

import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.LevelEntityGetter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Sable wraps the level entity getter in {@code SubLevelInclusiveLevelEntityGetter}.
 * ImmPtl's fast entity traversal needs the vanilla section storage behind it.
 */
@Mixin(targets = "dev.ryanhcode.sable.util.SubLevelInclusiveLevelEntityGetter")
public abstract class MixinSubLevelInclusiveLevelEntityGetter implements IELevelEntityGetterAdapter {
    @Shadow
    @Final
    private LevelEntityGetter<?> delegate;
    
    @Override
    public EntitySectionStorage<?> getCache() {
        return ((IELevelEntityGetterAdapter) this.delegate).getCache();
    }
    
    @Override
    public EntityLookup<?> getIndex() {
        return ((IELevelEntityGetterAdapter) this.delegate).getIndex();
    }
}
