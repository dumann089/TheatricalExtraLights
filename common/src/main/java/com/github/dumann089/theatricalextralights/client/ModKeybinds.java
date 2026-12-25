
package com.github.dumann089.theatricalextralights.client;

import com.github.dumann089.theatricalextralights.client.gui.ExtraLightsSettingsScreen;
import com.github.dumann089.theatricalextralights.client.gui.ShowManagerScreen;
import com.github.dumann089.theatricalextralights.show.ShowRecorder;
import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class ModKeybinds {

    public static final KeyMapping CONFIG_MENU = new KeyMapping(
            "key.theatricalextralights.config",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            "category.theatricalextralights"
    );

    public static final KeyMapping BROADCAST_ZOOM_IN = new KeyMapping(
            "key.theatricalextralights.broadcast_zoom_in",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_PERIOD,
            "category.theatricalextralights"
    );

    public static final KeyMapping BROADCAST_ZOOM_OUT = new KeyMapping(
            "key.theatricalextralights.broadcast_zoom_out",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_COMMA,
            "category.theatricalextralights"
    );

    public static final KeyMapping SHOW_MANAGER = new KeyMapping(
            "key.theatricalextralights.show_manager",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "category.theatricalextralights"
    );

    /** Foco e abertura das câmeras. */
    public static final KeyMapping BROADCAST_FOCUS_LOCK = broadcastKey("focus_lock", GLFW.GLFW_KEY_G);
    public static final KeyMapping BROADCAST_FOCUS_AUTO = broadcastKey("focus_auto", GLFW.GLFW_KEY_H);
    public static final KeyMapping BROADCAST_FOCUS_NEAR = broadcastKey("focus_near", GLFW.GLFW_KEY_V);
    public static final KeyMapping BROADCAST_FOCUS_FAR = broadcastKey("focus_far", GLFW.GLFW_KEY_B);
    public static final KeyMapping BROADCAST_APERTURE_OPEN = broadcastKey("aperture_open", GLFW.GLFW_KEY_N);
    public static final KeyMapping BROADCAST_APERTURE_CLOSE = broadcastKey("aperture_close", GLFW.GLFW_KEY_M);

    private static KeyMapping broadcastKey(String name, int key) {
        return new KeyMapping("key.theatricalextralights.broadcast_" + name, InputConstants.Type.KEYSYM, key,
                "category.theatricalextralights");
    }

    /** Abre o menu global do público (Crowd Member). */
    public static final KeyMapping CROWD_MENU = new KeyMapping(
            "key.theatricalextralights.crowd_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            "category.theatricalextralights"
    );

    private static boolean registered;

    public static void register() {
        if (registered) return;
        registered = true;

        KeyMappingRegistry.register(CONFIG_MENU);
        KeyMappingRegistry.register(BROADCAST_ZOOM_IN);
        KeyMappingRegistry.register(BROADCAST_ZOOM_OUT);
        KeyMappingRegistry.register(CROWD_MENU);
        KeyMappingRegistry.register(BROADCAST_FOCUS_LOCK);
        KeyMappingRegistry.register(BROADCAST_FOCUS_AUTO);
        KeyMappingRegistry.register(BROADCAST_FOCUS_NEAR);
        KeyMappingRegistry.register(BROADCAST_FOCUS_FAR);
        KeyMappingRegistry.register(BROADCAST_APERTURE_OPEN);
        KeyMappingRegistry.register(BROADCAST_APERTURE_CLOSE);
        KeyMappingRegistry.register(SHOW_MANAGER);

        ClientTickEvent.CLIENT_POST.register(minecraft -> {
            ShowRecorder.tick(minecraft);

            while (CONFIG_MENU.consumeClick()) {
                minecraft.setScreen(
                        new ExtraLightsSettingsScreen(minecraft.screen)
                );
            }

            while (SHOW_MANAGER.consumeClick()) {
                if (minecraft.level == null || minecraft.player == null) {
                    continue;
                }

                if (minecraft.screen instanceof ShowManagerScreen) {
                    minecraft.setScreen(null);
                } else {
                    minecraft.setScreen(new ShowManagerScreen());
                }
            }
            while (CROWD_MENU.consumeClick()) {
                if (minecraft.level != null && minecraft.player != null && minecraft.screen == null) {
                    minecraft.setScreen(new com.github.dumann089.theatricalextralights.client.gui.CrowdControlScreen(
                            null, com.github.dumann089.theatricalextralights.client.crowd.CrowdClientState.findAimedEntity(minecraft, 96.0)));
                }
            }
        });
    }
}