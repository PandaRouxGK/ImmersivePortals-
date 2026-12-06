package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.pipeline.programs.SodiumPrograms;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.iris_portal_view.IrisPortalClipping;

import java.util.Map;

/**
 * Clips Iris' Sodium terrain G-buffer programs on Minecraft 26.1 (where Iris 1.11.4 calls
 * {@code TransformPatcher.patchSodium} from {@link SodiumPrograms#transformShaders} rather than
 * {@code ShaderCreator#create}). Shadow passes ({@code shadow == true}) are excluded.
 * Optional, applied only when both Iris and Sodium are loaded and verified by {@code IPCompatMixinPlugin}.
 */
@Mixin(value = SodiumPrograms.class, remap = false)
public class MixinIrisSodiumPrograms {
    @WrapOperation(
        method = "transformShaders",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/pipeline/transform/TransformPatcher;patchSodium(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/gl/blending/AlphaTest;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;Z)Ljava/util/Map;"
        )
    )
    private Map<PatchShaderType, String> ip_clipSodium(
        String name, String vertex, String geometry, String tessControl, String tessEval, String fragment,
        AlphaTest alpha, Object2ObjectMap<?, ?> textureMap, boolean shadow,
        Operation<Map<PatchShaderType, String>> original
    ) {
        Map<PatchShaderType, String> result = original.call(
            name, vertex, geometry, tessControl, tessEval, fragment, alpha, textureMap, shadow
        );
        IrisPortalClipping.onShaderCreatorHooked();
        return shadow ? result : IrisPortalClipping.patch(name, result);
    }
}
