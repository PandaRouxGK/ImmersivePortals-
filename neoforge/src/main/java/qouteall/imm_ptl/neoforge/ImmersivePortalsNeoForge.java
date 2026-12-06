package qouteall.imm_ptl.neoforge;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import qouteall.imm_ptl.core.IPModMain;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.network.ImmPtlNetworking;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.platform_specific.IPPlatform;
import qouteall.imm_ptl.core.platform_specific.NeoForgeIPPlatform;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.imm_ptl.core.platform_specific.RequiemCompat;
import qouteall.imm_ptl.peripheral.PeripheralModMain;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.ImplRemoteProcedureCall;
import qouteall.q_misc_util.MiscNetworking;
import qouteall.q_misc_util.dimension.DimensionIntId;

@Mod(NeoForgeIPPlatform.MOD_ID)
public class ImmersivePortalsNeoForge {

    public ImmersivePortalsNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        // Common initialization (mirrors Fabric's PeripheralModEntry + IPModEntry + MiscUtilModEntry)
        PeripheralModMain.init();
        IPModMain.init();
        RequiemCompat.init();
        ImplRemoteProcedureCall.init();
        MiscNetworking.init();
        DimensionIntId.init();

        if (IPPlatform.get().isModLoaded("dimthread")) {
            O_O.isDimensionalThreadingPresent = true;
            Helper.log("Dimensional Threading is present");
        }
        if (IPPlatform.get().isModLoaded("gravity_changer_q")) {
            GravityChangerInterface.invoker = new GravityChangerInterface.OnGravityChangerPresent();
            Helper.log("Gravity API is present");
        }

        // Mod-bus registry, datapack registry, payload, and configuration task registration
        modEventBus.addListener(RegisterEvent.class, ImmersivePortalsNeoForge::onRegister);
        modEventBus.addListener(DataPackRegistryEvent.NewRegistry.class, NeoForgeIPPlatform::flushDynamicRegistries);
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, ImmersivePortalsNeoForge::onRegisterPayloads);
        modEventBus.addListener(RegisterConfigurationTasksEvent.class, ImmersivePortalsNeoForge::onRegisterConfigTasks);

        if (FMLLoader.getCurrent().getDist().isClient()) {
            ImmersivePortalsNeoForgeClient.init(modEventBus, modContainer);
        }
    }

    private static void onRegister(RegisterEvent event) {
        event.register(Registries.TICKET_TYPE, helper ->
            IPModMain.registerTicketTypes(helper::register)
        );
        event.register(Registries.ENTITY_TYPE, helper ->
            IPModMain.registerEntityTypes(helper::register)
        );
        event.register(Registries.BLOCK, helper -> {
            IPModMain.registerBlocks(helper::register);
            PeripheralModMain.registerBlocks(helper::register);
        });
        event.register(Registries.ITEM, helper ->
            PeripheralModMain.registerItems(helper::register)
        );
        event.register(Registries.DATA_COMPONENT_TYPE, helper ->
            PeripheralModMain.registerDataComponentTypes(helper::register)
        );
        event.register(Registries.CHUNK_GENERATOR, helper ->
            PeripheralModMain.registerChunkGenerators(helper::register)
        );
        event.register(Registries.BIOME_SOURCE, helper ->
            PeripheralModMain.registerBiomeSources(helper::register)
        );
        event.register(Registries.CREATIVE_MODE_TAB, helper ->
            PeripheralModMain.registerCreativeTabs(helper::register)
        );
        NeoForgeIPPlatform.flushArgumentTypes(event);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        // Optional so vanilla clients reach ImmPtlNetworkConfig's explicit config check cleanly
        var registrar = event.registrar("1").optional();

        // Play C2S
        registrar.playToServer(
            ImmPtlNetworking.TeleportPacket.TYPE,
            ImmPtlNetworking.TeleportPacket.CODEC,
            (packet, ctx) -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    packet.handle(serverPlayer);
                }
            }
        );
        registrar.playToServer(
            ImplRemoteProcedureCall.C2SRPCPayload.TYPE,
            ImplRemoteProcedureCall.C2SRPCPayload.CODEC,
            (packet, ctx) -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    packet.handle(serverPlayer);
                }
            }
        );

        // Play S2C (client handlers are registered in RegisterClientPayloadHandlersEvent)
        registrar.playToClient(
            ImmPtlNetworking.PlayerPositionDimensionPacket.TYPE,
            ImmPtlNetworking.PlayerPositionDimensionPacket.CODEC
        );
        registrar.playToClient(
            ImmPtlNetworking.GlobalPortalSyncPacket.TYPE,
            ImmPtlNetworking.GlobalPortalSyncPacket.CODEC
        );
        registrar.playToClient(
            ImmPtlNetworking.PortalSyncPacket.TYPE,
            ImmPtlNetworking.PortalSyncPacket.CODEC
        );
        registrar.playToClient(
            PacketRedirection.Payload.TYPE,
            PacketRedirection.Payload.CODEC
        );
        registrar.playToClient(
            ImplRemoteProcedureCall.S2CRPCPayload.TYPE,
            ImplRemoteProcedureCall.S2CRPCPayload.CODEC
        );
        registrar.playToClient(
            MiscNetworking.DimIdSyncPacket.TYPE,
            MiscNetworking.DimIdSyncPacket.CODEC
        );

        // Configuration S2C & C2S
        registrar.configurationToClient(
            ImmPtlNetworkConfig.S2CConfigStartPacket.TYPE,
            ImmPtlNetworkConfig.S2CConfigStartPacket.CODEC
        );
        registrar.configurationToServer(
            ImmPtlNetworkConfig.C2SConfigCompletePacket.TYPE,
            ImmPtlNetworkConfig.C2SConfigCompletePacket.CODEC,
            (packet, ctx) -> {
                if (ctx.listener() instanceof ServerConfigurationPacketListenerImpl handler) {
                    packet.handle(handler);
                }
            }
        );
    }

    private static void onRegisterConfigTasks(RegisterConfigurationTasksEvent event) {
        if (!(event.getListener() instanceof ServerConfigurationPacketListenerImpl handler)) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        boolean canSend = event.getListener().hasChannel(ImmPtlNetworkConfig.S2CConfigStartPacket.TYPE);
        ImmPtlNetworkConfig.handleServerConfigureCheck(
            handler,
            server,
            canSend,
            () -> event.register(new ImmPtlNetworkConfig.ImmPtlConfigurationTask())
        );
    }
}
