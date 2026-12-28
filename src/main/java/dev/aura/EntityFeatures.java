package dev.aura;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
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

/**
 * Lightweight Aura resource-pack extensions inspired by ETF/EMF.
 *
 * Texture variants use: textures/entity/..._aura_1.png through _aura_8.png.
 * Simple model scale files use: aura/entity_models/<entity_id>.json
 * with {"scale": 1.0}. This is intentionally a small Aura format, not full
 * OptiFine CEM, ETF or EMF compatibility.
 */
public final class EntityFeatures {
    private static ResourceManager cachedManager;
    private static final Map<Identifier, List<Identifier>> TEXTURE_VARIANTS = new HashMap<>();
    private static final Map<Identifier, Float> MODEL_SCALES = new HashMap<>();

    private EntityFeatures() {}

    private static ResourceManager resources() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.getResourceManager();
    }

    private static void refreshCache(ResourceManager manager) {
        if (cachedManager != manager) {
            cachedManager = manager;
            TEXTURE_VARIANTS.clear();
            MODEL_SCALES.clear();
        }
    }

    public static Identifier textureVariant(Identifier original, LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityTextures || original == null
                || state == null || state.entityType == null || !original.getPath().endsWith(".png")) {
            return original;
        }
        ResourceManager manager = resources();
        refreshCache(manager);
        List<Identifier> variants = TEXTURE_VARIANTS.computeIfAbsent(original,
                key -> findVariants(manager, key));
        if (variants.isEmpty()) return original;

        Identifier typeId = Registries.ENTITY_TYPE.getId(state.entityType);
        long hash = 31L * typeId.hashCode();
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.x), 4);
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.z), 4);
        if (state.customName != null) hash = hash * 31L + state.customName.getString().hashCode();
        int index = (int) Math.floorMod(hash, variants.size());
        return variants.get(index);
    }

    private static List<Identifier> findVariants(ResourceManager manager, Identifier base) {
        String path = base.getPath();
        String stem = path.substring(0, path.length() - 4);
        List<Identifier> found = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            Identifier candidate = Identifier.of(base.getNamespace(), stem + "_aura_" + i + ".png");
            if (manager.getResource(candidate).isPresent()) found.add(candidate);
        }
        return found;
    }

    public static void applyModelScale(LivingEntity entity, LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityModels || entity == null || state == null) return;
        Identifier typeId = Registries.ENTITY_TYPE.getId(entity.getType());
        ResourceManager manager = resources();
        refreshCache(manager);
        float multiplier = MODEL_SCALES.computeIfAbsent(typeId, key -> readModelScale(manager, key));
        if (Float.isFinite(multiplier) && multiplier > 0.0f) state.baseScale *= multiplier;
    }

    private static float readModelScale(ResourceManager manager, Identifier entityType) {
        Identifier file = Identifier.of(entityType.getNamespace(),
                "aura/entity_models/" + entityType.getPath() + ".json");
        Optional<Resource> resource = manager.getResource(file);
        if (resource.isEmpty()) return 1.0f;
        try (InputStream input = resource.get().getInputStream()) {
            String source = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(source);
            if (!parsed.isJsonObject()) return 1.0f;
            JsonObject object = parsed.getAsJsonObject();
            if (!object.has("scale") || !object.get("scale").isJsonPrimitive()) return 1.0f;
            float scale = object.get("scale").getAsFloat();
            if (!Float.isFinite(scale)) return 1.0f;
            return Math.max(0.5f, Math.min(2.0f, scale));
        } catch (Exception ignored) {
            return 1.0f;
        }
    }
}
