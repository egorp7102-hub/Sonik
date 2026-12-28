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

/** Aura Client 1.21.4: общий набор меню, HUD, меток, локальных эффектов и компаньонов. */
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
    private static KeyBinding brightKey;
    private static KeyBinding sonarKey;
    private static KeyBinding markKey;
    private static KeyBinding graffitiKey;
    private boolean rightMouseDown;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        Packs.install();
        AuraScreen.applyTheme();
        menuKey = register("key.aura.menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
        zoomKey = register("key.aura.zoom", GLFW.GLFW_KEY_C);
        freelookKey = register("key.aura.freelook", GLFW.GLFW_KEY_LEFT_ALT);
        brightKey = register("key.aura.bright", GLFW.GLFW_KEY_G);
        sonarKey = register("key.aura.sonar", GLFW.GLFW_KEY_V);
        markKey = register("key.aura.mark", GLFW.GLFW_KEY_M);
        graffitiKey = register("key.aura.graffiti", GLFW.GLFW_KEY_N);

        Friends.load();
        Addons.register();
        HitSound.register();
        Target.register();

        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            Hud.tone(context);
            Effects.overlay(context);
            Notifications.render(context);
            Hud.render(context);
            Island.top(context, MinecraftClient.getInstance());
            Island.target(context, MinecraftClient.getInstance());
            Island.nearby(context, MinecraftClient.getInstance());
            Marks.hud(context, MinecraftClient.getInstance());
            Marks.healthTags(context, MinecraftClient.getInstance());
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static KeyBinding register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, key, CATEGORY));
    }

    private void tick(MinecraftClient client) {
        Notifications.tick(client);
        DynamicLights.tick(client);
        SmoothBoot.tick();
        InventoryTools.tick(client);
        KeyViz.tick(client);
        boolean rightDown = GLFW.glfwGetMouseButton(client.getWindow().getHandle(),
                GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (rightDown && !rightMouseDown && config.topBar && client.player != null && client.currentScreen == null) {
            var window = client.getWindow();
            double mx = client.mouse.getX() * window.getScaledWidth() / (double) window.getWidth();
            double my = client.mouse.getY() * window.getScaledHeight() / (double) window.getHeight();
            if (Island.isTopBarHit(client, window.getScaledWidth(), mx, my)) {
                client.setScreen(new TopBarSettingsScreen());
            }
        }
        rightMouseDown = rightDown;

        while (menuKey.wasPressed()) {
            if (client.currentScreen instanceof AuraScreen) client.setScreen(null);
            else if (client.currentScreen == null) client.setScreen(new AuraScreen());
        }




        boolean wanted = config.freelookEnabled && freelookKey.isPressed()
                && client.player != null && client.currentScreen == null;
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

        if (client.world != null && client.player != null) {
            while (brightKey.wasPressed()) {
                config.fullBright = !config.fullBright;
                config.save();
                Notifications.show(client, config.fullBright ? "Полная яркость включена" : "Полная яркость выключена");
            }
            while (sonarKey.wasPressed()) {
                Fx3D.sonar(client.player.getX(), client.player.getY() + 0.2, client.player.getZ());
            }
            while (markKey.wasPressed()) Marks.add(client);
            while (graffitiKey.wasPressed()) Graffiti.add(client);

            AutoFps.tick(client);
            Extras.tick(client);
            Effects.tick(client);
            World.tick(client);
            Skies.tick(client);
            Cosmetics.tick(client);
            Pets.tick(client);
            CombatFx.tick(client);
            Target.tick(client);
            Marks.world(client, System.currentTimeMillis());
            Graffiti.draw(client);
        } else {
            AutoFps.tick(client);
            Extras.tick(client);
            Effects.tick(client);
            CombatFx.tick(client);
            Target.tick(client);
        }
    }
}
