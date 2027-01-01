package dev.aura;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Танцы: читает анимации в формате Emotecraft и двигает модель своего игрока. Видно только вам. */
public final class Emotes {
    static final String[] FILES = {"tsundere_dance", "six_seven", "tsundere", "twerk"};
    static final String[] NAMES = {"Цундере-танец", "67", "Цундере", "Тверк"};
    private static final String[] PARTS = {"head", "body", "leftArm", "rightArm", "leftLeg", "rightLeg", "torso"};

    private record Key(float tick, String easing, float pitch, float yaw, float roll) {}

    private record Emote(float end, float returnTick, boolean loop, Map<String, List<Key>> parts) {}

    private static final Map<Integer, Emote> CACHE = new HashMap<>();
    public static KeyBinding key;
    private static Emote playing;
    private static long startedAt;
    private static Perspective before;
    private static double startX;
    private static double startY;
    private static double startZ;

    private Emotes() {}

    static boolean active() {
        return playing != null;
    }

    static int keyCode() {
        return KeyBindingHelper.getBoundKeyOf(key).getCode();
    }

    static void openWheel(MinecraftClient client) {
        if (client.player != null && client.currentScreen == null) client.setScreen(new EmoteWheelScreen());
    }

    static void play(MinecraftClient client, int index) {
        Emote emote = CACHE.computeIfAbsent(index, Emotes::load);
        if (emote == null || client.player == null) {
            Notifications.show(client, "Не удалось загрузить танец");
            return;
        }
        if (playing == null) before = client.options.getPerspective();
        playing = emote;
        startedAt = System.currentTimeMillis();
        startX = client.player.getX();
        startY = client.player.getY();
        startZ = client.player.getZ();
        client.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
    }

    static void stop(MinecraftClient client) {
        if (playing == null) return;
        playing = null;
        if (before != null) client.options.setPerspective(before);
    }

    static void tick(MinecraftClient client) {
        if (playing == null) return;
        if (client.player == null) {
            stop(client);
            return;
        }
        double dx = client.player.getX() - startX;
        double dy = client.player.getY() - startY;
        double dz = client.player.getZ() - startZ;
        boolean moved = dx * dx + dy * dy + dz * dz > 0.04;
        boolean finished = !playing.loop() && ticks() > playing.end();
        if (moved || finished || client.player.isSneaking() || client.player.hurtTime > 0 || client.player.handSwinging) {
            stop(client);
        }
    }

    private static float ticks() {
        return (System.currentTimeMillis() - startedAt) / 50f;
    }

    /** Вызывается из миксина после обычной анимации игрока. */
    public static void apply(PlayerEntityModel model, PlayerEntityRenderState state) {
        MinecraftClient client = MinecraftClient.getInstance();
        Emote e = playing;
        if (e == null || client.player == null || state.id != client.player.getId()) return;
        float t = ticks();
        if (e.loop() && t > e.end()) {
            float length = Math.max(1f, e.end() - e.returnTick());
            t = e.returnTick() + (t - e.end()) % length;
        }
        pose(model.head, e.parts().get("head"), t);
        pose(model.leftArm, e.parts().get("leftArm"), t);
        pose(model.rightArm, e.parts().get("rightArm"), t);
        pose(model.leftLeg, e.parts().get("leftLeg"), t);
        pose(model.rightLeg, e.parts().get("rightLeg"), t);

        // "torso": наклон вперёд с оттопыренным задом (свой параметр Aura)
        List<Key> torso = e.parts().get("torso");
        if (torso != null) {
            float lean = sample(torso, t)[0];
            float neckY = 12f - 12f * (float) Math.cos(lean);
            float neckZ = -5f * (float) Math.sin(lean);
            float hipZ = neckZ + 12f * (float) Math.sin(lean);
            model.body.pitch = lean;
            for (ModelPart part : new ModelPart[]{model.head, model.body, model.leftArm, model.rightArm}) {
                part.originY += neckY;
                part.originZ += neckZ;
            }
            float legPitch = -(float) Math.asin(Math.max(-1f, Math.min(1f, hipZ / 12f)));
            for (ModelPart part : new ModelPart[]{model.leftLeg, model.rightLeg}) {
                part.originZ += hipZ;
                part.pitch = legPitch;
            }
        }

        // "body" в Emotecraft поворачивает всего персонажа
        List<Key> body = e.parts().get("body");
        if (body == null) return;
        float[] r = sample(body, t);
        float cos = (float) Math.cos(r[1]);
        float sin = (float) Math.sin(r[1]);
        for (ModelPart part : new ModelPart[]{model.head, model.body, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg}) {
            float x = part.originX;
            float z = part.originZ;
            part.originX = x * cos + z * sin;
            part.originZ = z * cos - x * sin;
            part.yaw += r[1];
        }
        // наклон вбок вокруг бёдер: ноги остаются на месте
        float rc = (float) Math.cos(r[2]);
        float rs = (float) Math.sin(r[2]);
        for (ModelPart part : new ModelPart[]{model.head, model.body, model.leftArm, model.rightArm}) {
            float x = part.originX;
            float y = part.originY - 12f;
            part.originX = x * rc - y * rs;
            part.originY = 12f + x * rs + y * rc;
            part.roll += r[2];
        }
    }

    private static void pose(ModelPart part, List<Key> keys, float t) {
        if (keys == null) return;
        float[] r = sample(keys, t);
        part.pitch = r[0];
        part.yaw = r[1];
        part.roll = r[2];
    }

    private static float[] sample(List<Key> keys, float t) {
        Key a = keys.get(0);
        Key b = a;
        for (Key k : keys) {
            if (k.tick() <= t) {
                a = k;
                b = k;
            } else {
                b = k;
                break;
            }
        }
        float f = b.tick() > a.tick() ? Math.max(0f, Math.min(1f, (t - a.tick()) / (b.tick() - a.tick()))) : 0f;
        // как в Emotecraft: тип плавности берётся у начального кадра
        f = switch (a.easing()) {
            case "EASEINOUTQUAD" -> f < 0.5f ? 2f * f : 1f - (2f - 2f * f) * (2f - 2f * f) / 2f;
            case "EASEOUTQUAD" -> 1f - (1f - f) * (1f - f);
            case "EASEINQUAD" -> f * f;
            default -> f;
        };
        return new float[]{a.pitch() + (b.pitch() - a.pitch()) * f, a.yaw() + (b.yaw() - a.yaw()) * f,
                a.roll() + (b.roll() - a.roll()) * f};
    }

    private static Emote load(int index) {
        try (InputStream in = Emotes.class.getResourceAsStream("/assets/aura/emotes/" + FILES[index] + ".json")) {
            if (in == null) return null;
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonObject e = root.has("emote") ? root.getAsJsonObject("emote") : root;
                boolean degrees = e.has("degrees") && e.get("degrees").getAsBoolean();
                float scale = degrees ? (float) (Math.PI / 180.0) : 1f;
                Map<String, List<Key>> parts = new HashMap<>();
                for (JsonElement element : e.getAsJsonArray("moves")) {
                    JsonObject move = element.getAsJsonObject();
                    float tick = move.get("tick").getAsFloat();
                    String easing = move.has("easing") ? move.get("easing").getAsString() : "EASEINOUTQUAD";
                    for (String name : PARTS) {
                        if (!move.has(name)) continue;
                        JsonObject p = move.getAsJsonObject(name);
                        parts.computeIfAbsent(name, n -> new ArrayList<>()).add(new Key(tick, easing,
                                value(p, "pitch") * scale, value(p, "yaw") * scale, value(p, "roll") * scale));
                    }
                }
                for (List<Key> keys : parts.values()) keys.sort(Comparator.comparingDouble(Key::tick));
                return new Emote(e.get("endTick").getAsFloat(),
                        e.has("returnTick") ? e.get("returnTick").getAsFloat() : 0f,
                        e.has("isLoop") && e.get("isLoop").getAsBoolean(), parts);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static float value(JsonObject object, String name) {
        return object.has(name) ? object.get(name).getAsFloat() : 0f;
    }
}
