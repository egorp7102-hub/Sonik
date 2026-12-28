package dev.aura;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lightweight Aura resource-pack extensions inspired by ETF and EMF.
 *
 * Entity texture variants live beside the original texture and use suffixes
 * _aura_1.png through _aura_8.png. Simple scale profiles live at
 * <namespace>:aura/entity_models/<entity-id>.json and contain {"scale": 1.0}.
 * This is an Aura-specific subset, not full ETF/EMF format compatibility.
 */
public final class EntityFeatures {
    private static ResourceManager cachedManager;
    private static final Map<Identifier, List<Identifier>> TEXTURES = new HashMap<>();
    private static final Map<String, Float> SCALES = new HashMap<>();

    private EntityFeatures() {}

    private static ResourceManager manager() {
        return Minecraft.getInstance().getResourceManager();
    }

    private static void refresh(ResourceManager manager) {
        if (cachedManager != manager) {
            cachedManager = manager;
            TEXTURES.clear();
            SCALES.clear();
        }
    }

    public static Identifier textureVariant(Identifier original, LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityTextures
                || original == null || state == null || state.entityType == null
                || !original.getPath().endsWith(".png")) return original;

        ResourceManager resources = manager();
        refresh(resources);
        List<Identifier> variants = TEXTURES.computeIfAbsent(original, key -> {
            String path = key.getPath();
            String stem = path.substring(0, path.length() - 4);
            List<Identifier> found = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                Identifier candidate = Identifier.fromNamespaceAndPath(
                        key.getNamespace(), stem + "_aura_" + i + ".png");
                if (resources.getResource(candidate).isPresent()) found.add(candidate);
            }
            return found;
        });
        if (variants.isEmpty()) return original;

        String entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(state.entityType).toString();
        long hash = 31L * entityId.hashCode();
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.x), 4);
        hash = hash * 31L + Math.floorDiv((int) Math.floor(state.z), 4);
        return variants.get((int) Math.floorMod(hash, variants.size()));
    }

    public static void applyModelScale(net.minecraft.world.entity.LivingEntity entity,
                                       LivingEntityRenderState state) {
        if (AuraClient.config == null || !AuraClient.config.entityModels
                || entity == null || state == null) return;
        ResourceManager resources = manager();
        refresh(resources);
        String entityId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(entity.getType()).toString();
        float multiplier = SCALES.computeIfAbsent(entityId, id -> readScale(resources, id));
        if (Float.isFinite(multiplier) && multiplier > 0.0F) {
            state.scale *= multiplier;
        }
    }

    private static float readScale(ResourceManager resources, String entityId) {
        int split = entityId.indexOf(':');
        if (split <= 0) return 1.0F;
        String namespace = entityId.substring(0, split);
        String path = entityId.substring(split + 1);
        Identifier profile = Identifier.fromNamespaceAndPath(namespace,
                "aura/entity_models/" + path + ".json");
        Optional<Resource> resource = resources.getResource(profile);
        if (resource.isEmpty()) return 1.0F;
        try (InputStream input = resource.get().open()) {
            JsonElement parsed = JsonParser.parseString(
                    new String(input.readAllBytes(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return 1.0F;
            JsonObject object = parsed.getAsJsonObject();
            if (!object.has("scale")) return 1.0F;
            float value = object.get("scale").getAsFloat();
            if (!Float.isFinite(value)) return 1.0F;
            return Math.max(0.5F, Math.min(2.0F, value));
        } catch (Exception ignored) {
            return 1.0F;
        }
    }
}
