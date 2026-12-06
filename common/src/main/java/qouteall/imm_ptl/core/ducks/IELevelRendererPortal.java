package qouteall.imm_ptl.core.ducks;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.jetbrains.annotations.Nullable;

public interface IELevelRendererPortal {
    CloudRenderer ip_getCloudRenderer();
    
    void ip_setCloudRenderer(CloudRenderer renderer);

    @Nullable ViewArea ip_getViewArea();

    ObjectArrayList<SectionRenderDispatcher.RenderSection> ip_getVisibleSections();

    @Nullable SkyRenderer ip_getSkyRenderer();

    LevelRenderState ip_getLevelRenderState();
}
