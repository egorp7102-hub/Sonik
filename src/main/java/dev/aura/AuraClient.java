package dev.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class AuraClient implements ClientModInitializer {
    public static Config config;
    public static KeyBinding zoomKey;
    public static boolean freelook;
    public static float lookYaw;
    public static float lookPitch;

    private static KeyBinding menuKey;
    private static KeyBinding freelookKey;
    private static KeyBinding brightKey;
    private static KeyBinding sonarKey;
    private static KeyBinding hitboxKey;
    private static KeyBinding markKey;
    private static KeyBinding graffitiKey;
    private static KeyBinding photoKey;
    private static KeyBinding messageKey;
    private static KeyBinding petKey;
    private static KeyBinding phraseKey;
    private static KeyBinding timerKey;
    private static KeyBinding timerResetKey;
    private static Perspective previousPerspective;
    private boolean rightMouseDown;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        Packs.install();
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("aura", "main"));
        menuKey = register("key.aura.menu", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
        zoomKey = register("key.aura.zoom", GLFW.GLFW_KEY_C, category);
        freelookKey = register("key.aura.freelook", GLFW.GLFW_KEY_LEFT_ALT, category);

        brightKey = register("key.aura.bright", GLFW.GLFW_KEY_G, category);
        sonarKey = register("key.aura.sonar", GLFW.GLFW_KEY_V, category);

        hitboxKey = register("key.aura.hitboxes", GLFW.GLFW_KEY_H, category);
        graffitiKey = register("key.aura.graffiti", GLFW.GLFW_KEY_N, category);
        markKey = register("key.aura.mark", GLFW.GLFW_KEY_M, category);
        Emotes.key = register("key.aura.emotes", GLFW.GLFW_KEY_B, category);

        photoKey = register("key.aura.photo", GLFW.GLFW_KEY_O, category);
        timerKey = register("key.aura.timer", GLFW.GLFW_KEY_J, category);
        timerResetKey = register("key.aura.timer_reset", GLFW.GLFW_KEY_K, category);

        messageKey = register("key.aura.message", GLFW.GLFW_KEY_U, category);
        petKey = register("key.aura.pet", GLFW.GLFW_KEY_Y, category);
        phraseKey = register("key.aura.phrases", GLFW.GLFW_KEY_I, category);
        Friends.load();
        Addons.register();
        TitleSkin.register();
        Target.register();
        HitSound.register();
        MenuFx.register();
        Fun.register();
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof GameMenuScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Змейка"),
                        button -> client.setScreen(new GamesScreen(screen, GamesScreen.SNAKE))).dimensions(8, height - 28, 80, 20).build());
            }
        });
        ClientTickEvents.START_CLIENT_TICK.register(Photo::block);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) {
                helper.register(new CosmeticsFeature(player));
            }
        });
        HudElementRegistry.addFirst(Identifier.of("aura", "tone"), (context, tickCounter) -> Hud.tone(context));
        HudElementRegistry.addLast(Identifier.of("aura", "notifications"), (context, tickCounter) -> Notifications.render(context));
        HudElementRegistry.addLast(Identifier.of("aura", "hud"), (context, tickCounter) -> {
            Effects.overlay(context);
            Hud.render(context);
            Tools.hud(context);
            Fun.hud(context);
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static KeyBinding register(String name, int key, KeyBinding.Category category) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, key, category));
    }

    private void tick(MinecraftClient client) {
        boolean rightDown = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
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
            if (client.currentScreen instanceof AuraScreen) {
                client.setScreen(null);
            } else if (client.currentScreen == null) {
                client.setScreen(new AuraScreen());
            }
        }
        while (photoKey.wasPressed()) Photo.toggle(client);
        while (timerKey.wasPressed()) Tools.startStop();
        while (timerResetKey.wasPressed()) Tools.reset();
        Tools.tick(client);
        while (petKey.wasPressed()) Fun.pet(client);
        Fun.tick(client);
        while (phraseKey.wasPressed()) {
            if (client.currentScreen == null && client.player != null) client.setScreen(new PhraseScreen());
        }
        while (messageKey.wasPressed()) QuickChat.send(client);
        Music.tick();
        boolean wanted = !Photo.active && config.freelookEnabled && freelookKey.isPressed() && client.player != null && client.currentScreen == null;
        if (wanted && !freelook) {
            previousPerspective = client.options.getPerspective();
            lookYaw = client.player.getYaw();
            lookPitch = client.player.getPitch();
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            freelook = true;
        } else if (!wanted && freelook && !Photo.active) {
            client.options.setPerspective(previousPerspective);
            freelook = false;
        }
        Notifications.tick(client);
        KeyViz.tick(client);
        AutoFps.tick(client);
        Target.tick(client);
        World.tick(client);
        CombatFx.tick(client);
        while (brightKey.wasPressed()) {
            config.fullBright = !config.fullBright;
            config.save();
            Notifications.show(client, config.fullBright ? "Полная яркость включена" : "Полная яркость выключена");
        }
        while (sonarKey.wasPressed()) Extras.sonar(client);
        while (markKey.wasPressed()) Marks.add(client);
        while (graffitiKey.wasPressed()) Graffiti.open(client);
        while (Emotes.key.wasPressed()) Emotes.openWheel(client);
        Emotes.tick(client);
        Extras.tick(client);
        Effects.tick(client);
        Cosmetics.tick(client);
        while (hitboxKey.wasPressed()) {
            config.hitboxes = (config.hitboxes + 1) % 4;
            config.save();
            Notifications.show(client, "Режим hitboxes: " + config.hitboxes);
        }
    }
}
