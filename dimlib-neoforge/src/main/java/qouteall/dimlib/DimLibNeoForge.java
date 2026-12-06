package qouteall.dimlib;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import qouteall.dimlib.config.DimLibConfig;
import qouteall.dimlib.ducks.IMinecraftServer;

@Mod(DimLibConstants.MODID)
public class DimLibNeoForge {
    public DimLibNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        DimLibConstants.LOGGER.info("DimLib initializing (NeoForge)");

        DynamicDimensionsImpl.init();
        DimensionTemplate.init();
        DimLibConfig.load();

        modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> {
            var registrar = event.registrar("1").optional();
            registrar.playToClient(
                DimLibNetworking.DimSyncPacket.TYPE,
                DimLibNetworking.DimSyncPacket.CODEC
            );
        });

        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event ->
            DimsCommand.register(event.getDispatcher())
        );

        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event ->
            ((IMinecraftServer) event.getServer()).dimlib_processTasks()
        );

        if (FMLLoader.getCurrent().getDist().isClient()) {
            DimLibNeoForgeClient.init(modEventBus, modContainer);
        }
    }
}
