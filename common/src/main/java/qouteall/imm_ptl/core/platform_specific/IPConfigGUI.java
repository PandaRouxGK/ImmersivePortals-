package qouteall.imm_ptl.core.platform_specific;

import me.shedaniel.autoconfig.AutoConfig;
import net.minecraft.client.gui.screens.Screen;

public class IPConfigGUI {
    public static Screen createClothConfigScreen(Screen parent) {
        return me.shedaniel.autoconfig.AutoConfigClient.getConfigScreen(IPConfig.class, parent).get();
    }
}
