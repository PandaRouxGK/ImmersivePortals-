package qouteall.dimlib;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import qouteall.dimlib.config.DimLibConfigScreen;

public final class DimLibNeoForgeClient {
    private DimLibNeoForgeClient() {
    }

    public static void init(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(RegisterClientPayloadHandlersEvent.class, event ->
            event.register(
                DimLibNetworking.DimSyncPacket.TYPE,
                (payload, ctx) -> payload.handle(Minecraft.getInstance().getConnection())
            )
        );

        modContainer.registerExtensionPoint(
            IConfigScreenFactory.class,
            (container, parent) -> new DimLibConfigScreen(parent)
        );
    }
}
