package qouteall.dimlib;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import qouteall.dimlib.config.DimLibConfigScreen;

public final class DimLibForgeClient {
    private DimLibForgeClient() {
    }

    public static void init(FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory(DimLibConfigScreen::new)
        );
    }

    public static void handleDimSync(DimLibNetworking.DimSyncPacket payload) {
        payload.handle(Minecraft.getInstance().getConnection());
    }
}
