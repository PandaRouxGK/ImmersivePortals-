package qouteall.imm_ptl.core;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class IPMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    
    }
    
    @Override
    public String getRefMapperConfig() {
        return null;
    }
    
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (FabricLoader.getInstance().isModLoaded("porting_lib")) {
            if (mixinClassName.contains("MixinRenderTarget") || mixinClassName.contains("MixinMainTarget")) {
                return false;
            }
        }
        
        // Sable redirects Entity.move -> Entity.collide to add sub-level collision.
        // Two redirects cannot target the same call: with Sable, the portal collision is
        // applied inside Entity.collide instead (see MixinEntity_CollidePortal).
        if (FabricLoader.getInstance().isModLoaded("sable")) {
            if (mixinClassName.endsWith("MixinEntity_MoveCollision")) {
                return false;
            }
            // Sable redirects Entity.position() inside TrackedEntity.updatePlayer
            if (mixinClassName.endsWith("MixinTrackedEntity_SuppressVanilla")) {
                return false;
            }
        }
        else if (mixinClassName.endsWith("MixinEntity_CollidePortal")) {
            return false;
        }
        
        // this one targets a Sable class
        if (!FabricLoader.getInstance().isModLoaded("sable")
            && (mixinClassName.endsWith("MixinSubLevelInclusiveLevelEntityGetter")
            || mixinClassName.endsWith("MixinSubLevelContainer_ClientAllocate"))) {
            return false;
        }
        
        return true;
    }
    
    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    
    }
    
    @Override
    public List<String> getMixins() {
        return null;
    }
    
    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    
    }
    
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    
    }
}
