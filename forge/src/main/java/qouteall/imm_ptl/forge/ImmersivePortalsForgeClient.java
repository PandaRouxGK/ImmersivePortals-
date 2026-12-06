package qouteall.imm_ptl.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.IPModMainClient;
import qouteall.imm_ptl.core.commands.ClientDebugCommand;
import qouteall.imm_ptl.core.compat.IPModInfoChecking;
import qouteall.imm_ptl.core.compat.iris_compatibility.ExperimentalIrisPortalRenderer;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.network.ImmPtlNetworkConfig;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.platform_specific.IPPlatform;
import qouteall.imm_ptl.core.platform_specific.IPVanillaConfigScreen;
import qouteall.imm_ptl.core.portal.BreakableMirror;
import qouteall.imm_ptl.core.portal.EndPortalEntity;
import qouteall.imm_ptl.core.portal.LoadingIndicatorEntity;
import qouteall.imm_ptl.core.portal.Mirror;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalTrackedPortal;
import qouteall.imm_ptl.core.portal.global_portals.VerticalConnectingPortal;
import qouteall.imm_ptl.core.portal.global_portals.WorldWrappingPortal;
import qouteall.imm_ptl.core.portal.nether_portal.GeneralBreakablePortal;
import qouteall.imm_ptl.core.portal.nether_portal.NetherPortalEntity;
import qouteall.imm_ptl.core.render.LoadingIndicatorRenderer;
import qouteall.imm_ptl.core.render.PortalEntityRenderer;
import qouteall.imm_ptl.core.render.context_management.RenderStates;
import qouteall.imm_ptl.peripheral.PeripheralModMain;
import qouteall.q_misc_util.CustomTextOverlay;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.ImplRemoteProcedureCall;
import qouteall.q_misc_util.MiscNetworking;

import java.util.List;
import java.util.function.Consumer;

public final class ImmersivePortalsForgeClient {
    private static boolean clientDebugCommandRegistered = false;

    private ImmersivePortalsForgeClient() {
    }

    public static void init(FMLJavaModLoadingContext context) {
        FMLClientSetupEvent.getBus(context.getModBusGroup())
            .addListener(ImmersivePortalsForgeClient::onClientSetup);
        EntityRenderersEvent.RegisterRenderers.BUS
            .addListener(ImmersivePortalsForgeClient::onRegisterRenderers);
        AddGuiOverlayLayersEvent.BUS
            .addListener(ImmersivePortalsForgeClient::onAddGuiOverlayLayers);

        // Lightweight vanilla config screen (no Cloth Config required on Forge 26.x)
        context.registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory(IPVanillaConfigScreen::new)
        );

        ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(event ->
            ImmPtlNetworkConfig.onClientJoin()
        );
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event ->
            ImmPtlNetworkConfig.onClientLoginInit()
        );
    }

    public static void handleRedirectedPayload(
        PacketRedirection.Payload packet,
        CustomPayloadEvent.Context ctx
    ) {
        if (ctx.getConnection().getPacketListener() instanceof ClientGamePacketListener gameListener) {
            packet.handle(gameListener, new ClientboundCustomPayloadPacket(packet));
        }
    }

    public static void registerEndClientTick(Consumer<Minecraft> listener) {
        TickEvent.ClientTickEvent.Post.BUS.addListener(event ->
            listener.accept(Minecraft.getInstance())
        );
    }

    public static void registerClientDebugCommand() {
        if (clientDebugCommandRegistered) {
            return;
        }
        clientDebugCommandRegistered = true;
        RegisterClientCommandsEvent.BUS.addListener(event ->
            ClientDebugCommand.register(
                event.getDispatcher(),
                (src, msg) -> src.sendSuccess(() -> msg, false)
            )
        );
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            PeripheralModMain.initClient();
            IPModMainClient.init();
            ImplRemoteProcedureCall.initClient();
            MiscNetworking.initClient();

            // Register F3 debug overlay entry directly (DebugScreenEntries.register is public in MC 26.x)
            DebugScreenEntries.register(
                Identifier.fromNamespaceAndPath("immersive_portals", "portal_debug"),
                (displayer, level, clientChunk, serverChunk) -> {
                    List<String> lines = RenderStates.collectDebugText();
                    if (IPGlobal.moveDebugTextToTop) {
                        lines.forEach(displayer::addPriorityLine);
                    }
                    else {
                        lines.forEach(displayer::addLine);
                    }
                }
            );

            if (IPPlatform.get().isModLoaded("sodium")) {
                Helper.log("Sodium is present");
                SodiumInterface.invoker = new SodiumInterface.OnSodiumPresent();
            }
            else {
                Helper.log("Sodium is not present");
            }

            if (IPPlatform.get().isModLoaded("iris")) {
                Helper.log("Iris is present");
                try {
                    IrisInterface.invoker = (IrisInterface.Invoker) Class.forName(
                        "qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterfaceOnPresent"
                    ).getDeclaredConstructor().newInstance();
                }
                catch (Throwable e) {
                    Helper.err("Failed to initialize the Iris compatibility, shader packs will hide portal views: " + e);
                }
                ExperimentalIrisPortalRenderer.init();
            }
            else {
                Helper.log("Iris is not present");
            }

            IPModInfoChecking.initClient();
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        EntityType<?>[] portalTypes = new EntityType<?>[]{
            Portal.ENTITY_TYPE,
            NetherPortalEntity.ENTITY_TYPE,
            EndPortalEntity.ENTITY_TYPE,
            Mirror.ENTITY_TYPE,
            BreakableMirror.ENTITY_TYPE,
            GlobalTrackedPortal.ENTITY_TYPE,
            WorldWrappingPortal.ENTITY_TYPE,
            VerticalConnectingPortal.ENTITY_TYPE,
            GeneralBreakablePortal.ENTITY_TYPE
        };
        for (EntityType<?> entityType : portalTypes) {
            event.registerEntityRenderer(
                (EntityType) entityType,
                (EntityRendererProvider) PortalEntityRenderer::new
            );
        }
        event.registerEntityRenderer(
            LoadingIndicatorEntity.entityType,
            LoadingIndicatorRenderer::new
        );
    }

    private static void onAddGuiOverlayLayers(AddGuiOverlayLayersEvent event) {
        event.getLayeredDraw().add(
            Identifier.fromNamespaceAndPath("immersive_portals", "custom_text_overlay"),
            CustomTextOverlay::render
        );
    }
}
