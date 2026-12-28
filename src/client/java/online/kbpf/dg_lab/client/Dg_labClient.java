package online.kbpf.dg_lab.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import online.kbpf.dg_lab.Dg_lab;
import online.kbpf.dg_lab.client.Tool.DGWaveformTool;
import online.kbpf.dg_lab.client.command.Default;
import online.kbpf.dg_lab.client.Config.ModConfig;
import online.kbpf.dg_lab.client.Config.StrengthConfig;
import online.kbpf.dg_lab.client.Config.WaveformConfig;
import online.kbpf.dg_lab.client.entity.Waveform.Waveform;
import online.kbpf.dg_lab.client.hud.hud;
import online.kbpf.dg_lab.client.screen.ConfigScreen;
import online.kbpf.dg_lab.client.webSocketServer.webSocketServer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLScancode;

import java.net.InetSocketAddress;
import java.util.Map;



public class Dg_labClient implements ClientModInitializer {

    public static webSocketServer webSocketServer = null;
    public static StrengthConfig strengthConfig = new StrengthConfig();
    public static final ModConfig modConfig = ModConfig.loadJson();
    public static Map<String, Waveform> waveformMap = WaveformConfig.LoadWaveform();
    public static boolean twoPlayerMode = false;
    public static String secondPlayer = "null";
    private static KeyMapping stopKey;

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Dg_lab.MODID, "key_category"));
    private static KeyMapping keyBinding;

    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath("dglab", "hud");


    @Override
    public void onInitializeClient() {



        //注册连接的服务器
        webSocketServer = new webSocketServer(new InetSocketAddress(modConfig.getServerPort()));

        strengthConfig = online.kbpf.dg_lab.client.Config.StrengthConfig.loadJson();

        DGWaveformTool.updateDuration();

        hud tntHud = new hud();
        HudElementRegistry.addLast(HUD_ID, tntHud);

        keyBinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "打开配置界面",
                InputConstants.Type.KEYBOARD,
                SDLScancode.SDL_SCANCODE_O,
                CATEGORY

        ));

        stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "DG-Lab 全部停止", InputConstants.Type.KEYBOARD, SDLScancode.SDL_SCANCODE_P, CATEGORY));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                client -> webSocketServer.shutdown());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> webSocketServer.emergencyStop());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (stopKey.consumeClick()) webSocketServer.emergencyStop();
            while (keyBinding.consumeClick()) {
                client.gui.setScreen(new ConfigScreen());
            }
        });
        //指令定义
        Default.register(modConfig, strengthConfig, webSocketServer);

        if(modConfig.getAutoStartWebSocketServer()) webSocketServer.ensureStarted();
    }



    public static webSocketServer getServer() {
        return webSocketServer;
    }

    public static StrengthConfig getStrengthConfig() {
        return strengthConfig;
    }
}
