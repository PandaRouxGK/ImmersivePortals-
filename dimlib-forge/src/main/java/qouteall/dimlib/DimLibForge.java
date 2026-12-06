package qouteall.dimlib;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import qouteall.dimlib.config.DimLibConfig;
import qouteall.dimlib.ducks.IMinecraftServer;

@Mod(DimLibConstants.MODID)
public class DimLibForge {
    public static final Channel<CustomPacketPayload> CHANNEL = ChannelBuilder
        .named(Identifier.fromNamespaceAndPath(DimLibConstants.MODID, "main"))
        .networkProtocolVersion(1)
        .optional()
        .payloadChannel()
        .play()
        .clientbound()
        .add(
            DimLibNetworking.DimSyncPacket.TYPE,
            StreamCodec.<RegistryFriendlyByteBuf, DimLibNetworking.DimSyncPacket>of(
                DimLibNetworking.DimSyncPacket.CODEC::encode,
                DimLibNetworking.DimSyncPacket.CODEC::decode
            ),
            (payload, ctx) -> {
                // Schedule onto Minecraft#packetProcessor() so DimSyncPacket runs in exact FIFO
                // order with vanilla play packets and Immersive Portals redirected packets.
                DimLibForgeClient.handleDimSyncPacket(payload, ctx);
                ctx.setPacketHandled(true);
            }
        )
        .build();

    public DimLibForge(FMLJavaModLoadingContext context) {
        DimLibConstants.LOGGER.info("DimLib initializing (Forge)");

        DynamicDimensionsImpl.init();
        DimensionTemplate.init();
        DimLibConfig.load();

        RegisterCommandsEvent.BUS.addListener(event ->
            DimsCommand.register(event.getDispatcher())
        );

        TickEvent.ServerTickEvent.Post.BUS.addListener(event ->
            ((IMinecraftServer) event.server()).dimlib_processTasks()
        );

        if (FMLLoader.getDist().isClient()) {
            DimLibForgeClient.init(context);
        }
    }
}
