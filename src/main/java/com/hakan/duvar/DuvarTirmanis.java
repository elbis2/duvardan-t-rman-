package com.example.wallclimb;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class WallClimbMod implements ClientModInitializer {
    public static boolean enabled = true;
    private static KeyBinding toggleKey;
    private final WallClimbController controller = new WallClimbController();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.wallclimb.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "category.wallclimb.main"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("§6[WallClimb] §fDurum: " + (enabled ? "§aAÇIK" : "§cKAPALI")),
                            true
                    );
                }
            }

            if (enabled) {
                controller.onTick(client);
            } else {
                controller.reset();
            }
        });
    }
}
