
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

    private static boolean registered;

    public static void register() {
        if (registered) return;
        registered = true;

        KeyMappingRegistry.register(CONFIG_MENU);
        KeyMappingRegistry.register(BROADCAST_ZOOM_IN);
        KeyMappingRegistry.register(BROADCAST_ZOOM_OUT);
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
        });
    }
}