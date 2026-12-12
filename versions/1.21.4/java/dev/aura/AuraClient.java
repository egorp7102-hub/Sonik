package dev.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/** Aura Client для Minecraft 1.21.4: ядро (HUD, клавиатура и мышь, прицел, цвет экрана, зум, фрилук, меню). */
public class AuraClient implements ClientModInitializer {
    public static Config config;
    public static KeyBinding zoomKey;
    public static boolean freelook;
    public static float lookYaw;
    public static float lookPitch;

    private static final String CATEGORY = "key.category.aura.main";
    private static KeyBinding menuKey;
    private static KeyBinding freelookKey;
    private static Perspective previousPerspective;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        Packs.install();
        AuraScreen.applyTheme();
        menuKey = register("key.aura.menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
        zoomKey = register("key.aura.zoom", GLFW.GLFW_KEY_C);
        freelookKey = register("key.aura.freelook", GLFW.GLFW_KEY_LEFT_ALT);
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            Hud.tone(context);
            Hud.render(context);
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientTickEvents.END_CLIENT_TICK.register(AutoFps::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Extras::tick);
    }

    private static KeyBinding register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, key, CATEGORY));
    }

    private void tick(MinecraftClient client) {
        while (menuKey.wasPressed()) {
            if (client.currentScreen == null) client.setScreen(new AuraScreen());
        }
        boolean wanted = freelookKey.isPressed() && client.player != null && client.currentScreen == null;
        if (wanted && !freelook) {
            previousPerspective = client.options.getPerspective();
            lookYaw = client.player.getYaw();
            lookPitch = client.player.getPitch();
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            freelook = true;
        } else if (!wanted && freelook) {
            client.options.setPerspective(previousPerspective);
            freelook = false;
        }
    }
}
