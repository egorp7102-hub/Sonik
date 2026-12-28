package dev.aura;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lightweight Aura texture variants and simple entity model-scale resources (not full ETF/EMF). */
public final class EntityFeatures {
    private static ResourceManager cachedManager;
    private static final Map<Identifier, List<Identifier>> TEXTURES = new HashMap<>();
    private static final Map<String, Float> SCALES = new HashMap<>();
    private EntityFeatures() {}

    private static ResourceManager resources() {
        return MinecraftClient.getInstance().getResourceManager();
    }

    private static void refresh(ResourceManager manager) {
        if (cachedManager != manager) {
            cachedManager = manager;
            TEXTURES.clear();
            SCALES.clear();
        }
    }

    public static Identifier textureVariant(Identifier original, LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityTextures || original == null
                || state == null || !original.getPath().endsWith(".png")) return original;
        ResourceManager manager = resources();
        refresh(manager);
        List<Identifier> variants = TEXTURES.computeIfAbsent(original, key -> {
            String path = key.getPath();
            String stem = path.substring(0, path.length() - 4);
            List<Identifier> found = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                Identifier candidate = Identifier.of(key.getNamespace(), stem + "_aura_" + i + ".png");
                if (manager.getResource(candidate).isPresent()) found.add(candidate);
            }
            return found;
        });
        if (variants.isEmpty()) return original;

        String typeId = ((AuraEntityTypeState) state).aura$getEntityTypeId();
        long hash = 31L * typeId.hashCode();
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.x), 4);
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.z), 4);
        if (state.customName != null) hash = hash * 31L + state.customName.getString().hashCode();
        return variants.get((int) Math.floorMod(hash, variants.size()));
    }

    public static void applyModelScale(String typeId, LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityModels || typeId == null
                || typeId.isEmpty() || state == null) return;
        ResourceManager manager = resources();
        refresh(manager);
        float scale = SCALES.computeIfAbsent(typeId, key -> readScale(manager, key));
        if (Float.isFinite(scale) && scale > 0.0f) state.baseScale *= scale;
    }

    private static float readScale(ResourceManager manager, String typeId) {
        Identifier file = Identifier.of("aura", "entity_models/" + typeId.replace(':', '/') + ".json");
        Optional<Resource> resource = manager.getResource(file);
        if (resource.isEmpty()) return 1.0f;
        try (InputStream input = resource.get().getInputStream()) {
            JsonElement parsed = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return 1.0f;
            JsonObject object = parsed.getAsJsonObject();
            if (!object.has("scale")) return 1.0f;
            float value = object.get("scale").getAsFloat();
            if (!Float.isFinite(value)) return 1.0f;
            return Math.max(0.5f, Math.min(2.0f, value));
        } catch (Exception ignored) {
            return 1.0f;
        }
    }
}
