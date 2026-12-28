package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.world.LightType;
import net.minecraft.registry.tag.BlockTags;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    private static final int WHITE = 0xFFFFFFFF;
    private static int panelColor() {
        int[] colors = {0xFF7A5CFF, 0xFF4C8CFF, 0xFFFF5C9A, 0xFF2EE08A, 0xFFFFC04C};
        int color = AuraClient.config.customHudColor >= 0
                ? AuraClient.config.customHudColor
                : colors[Math.floorMod(AuraClient.config.hudColor, colors.length)];
        return 0x90000000 | (color & 0x00FFFFFF);
    }
    private static final int PRESSED = 0xD0783CFF;

    /** Элементы, которые можно двигать, и их место по умолчанию. */
    /** Плашка с мягко закруглёнными углами. */
    public static void pill(DrawContext c, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        int radius = Math.min(4, Math.min(w / 2, h / 2));
        for (int row = 0; row < h; row++) {
            int inset = row < radius ? radius - row : (row >= h - radius ? row - (h - radius) + 1 : 0);
            c.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    /** Единый стиль небольших HUD-панелей Aura с тонким неоновым акцентом. */
    private static void hudPanel(DrawContext context, int x, int y, int width, int height, int color) {
        pill(context, x, y, width, height, color);
        if (width > 4 && height > 3) {
            context.fill(x + 3, y, x + width - 3, y + 1, 0x70C8A8FF);
            context.fill(x, y + 3, x + 1, y + height - 3, 0x409B78FF);
        }
    }

    public static final String[] ELEMENTS = {"info", "keys", "armor", "items", "effects"};
    private static final float[][] DEFAULTS = {{0.01f, 0.02f}, {0.01f, 0.32f}, {0.01f, 0.62f}, {0.90f, 0.62f}, {0.74f, 0.30f}};
    /** Где элементы нарисованы сейчас: x, y, ширина, высота. Нужно редактору. */
    public static final Map<String, int[]> BOUNDS = new HashMap<>();
    public static boolean editing;

    private static final Map<String, float[]> SMOOTH_POSITIONS = new HashMap<>();

    /** Smoothly follows saved HUD coordinates without changing their stored values. */
    private static int[] animatedPosition(String id, int targetX, int targetY, boolean enabled) {
        float[] position = SMOOTH_POSITIONS.get(id);
        if (position == null) {
            position = new float[]{targetX, targetY};
            SMOOTH_POSITIONS.put(id, position);
        } else {
            float factor = enabled ? 0.24f : 1.0f;
            position[0] += (targetX - position[0]) * factor;
            position[1] += (targetY - position[1]) * factor;
            if (Math.abs(position[0] - targetX) < 0.35f) position[0] = targetX;
            if (Math.abs(position[1] - targetY) < 0.35f) position[1] = targetY;
        }
        return new int[]{Math.round(position[0]), Math.round(position[1])};
    }


    public static Config.Pos position(String id) {
        return AuraClient.config.hud.computeIfAbsent(id, key -> {
            for (int i = 0; i < ELEMENTS.length; i++) {
                if (ELEMENTS[i].equals(key)) return new Config.Pos(DEFAULTS[i][0], DEFAULTS[i][1]);
            }
            return new Config.Pos(0.4f, 0.4f);
        });
    }

    /** Цветовой фильтр экрана и затемнение по краям. */
    public static void tone(DrawContext context) {
        Config c = AuraClient.config;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        if (c.screenTone != 0) {
            int[] colors = {0, 0xFF8A1E, 0x1E78FF, 0x8A3CFF, 0xFF3C5A, 0x222228, 0xE299FF, 0xD8C28A};
            int alpha = 14 + Math.floorMod(c.toneStrength, 3) * 14;
            context.fill(0, 0, w, h, (alpha << 24) | colors[Math.floorMod(c.screenTone, colors.length)]);
        }
        if (c.vignette) {
            for (int i = 0; i < 12; i++) {
                int color = (60 - i * 5) << 24;
                int a = i * 4;
                context.fill(a, a, w - a, a + 4, color);
                context.fill(a, h - a - 4, w - a, h - a, color);
                context.fill(a, a + 4, a + 4, h - a - 4, color);
                context.fill(w - a - 4, a + 4, w - a, h - a - 4, color);
            }
        }
    }


    // Кэш поверхности: не запрашиваем сотни блоков каждый кадр HUD.
    private static int[] minimapTerrainCache = new int[25 * 25];
    private static int[] minimapHeightCache = new int[25 * 25];
    private static int minimapCacheCenterX = Integer.MIN_VALUE;
    private static int minimapCacheCenterZ = Integer.MIN_VALUE;
    private static long minimapCacheWorldTime = Long.MIN_VALUE;
    private static net.minecraft.world.World minimapCacheWorld;
    private static final int[] minimapLootX = new int[96];
    private static final int[] minimapLootY = new int[96];
    private static final int[] minimapLootZ = new int[96];
    private static int minimapLootCount = 0;
    private static final int[] minimapOreX = new int[128];
    private static final int[] minimapOreY = new int[128];
    private static final int[] minimapOreZ = new int[128];
    private static final int[] minimapOreColor = new int[128];
    private static int minimapOreCount = 0;

    /** Узнаём низкую растительность по ID блока, не затрагивая обычные блоки травы. */
    private static boolean isMinimapVegetation(net.minecraft.block.BlockState state) {
        String id = net.minecraft.registry.Registries.BLOCK.getId(state.getBlock()).getPath();
        return id.equals("short_grass") || id.equals("tall_grass")
                || id.equals("fern") || id.equals("large_fern")
                || id.equals("dead_bush") || id.equals("vine")
                || id.equals("glow_lichen") || id.equals("moss_carpet")
                || id.equals("pink_petals") || id.equals("wildflowers")
                || id.equals("leaf_litter") || id.equals("hanging_roots")
                || id.equals("flowering_azalea") || id.equals("azalea");
    }

    private static void refreshMinimapTerrain(MinecraftClient client, double range) {
        int centerX = client.player.getBlockX();
        int centerZ = client.player.getBlockZ();
        long worldTime = client.world.getTime();
        boolean moved = Math.abs(centerX - minimapCacheCenterX) >= 2
                || Math.abs(centerZ - minimapCacheCenterZ) >= 2;
        if (client.world == minimapCacheWorld && !moved
                && worldTime - minimapCacheWorldTime < 10L) return;

        // Ищем контейнеры в ограниченной области текущего чанка и рядом по высоте.
        minimapLootCount = 0;
        int chunkMinX = (centerX >> 4) << 4;
        int chunkMinZ = (centerZ >> 4) << 4;
        int lootMinX = Math.max(chunkMinX, centerX - 8);
        int lootMaxX = Math.min(chunkMinX + 15, centerX + 8);
        int lootMinZ = Math.max(chunkMinZ, centerZ - 8);
        int lootMaxZ = Math.min(chunkMinZ + 15, centerZ + 8);
        for (int lx = lootMinX; lx <= lootMaxX && minimapLootCount < minimapLootX.length; lx++) {
            for (int lz = lootMinZ; lz <= lootMaxZ && minimapLootCount < minimapLootX.length; lz++) {
                for (int ly = Math.max(client.world.getBottomY(), client.player.getBlockY() - 12);
                        ly <= client.player.getBlockY() + 12 && minimapLootCount < minimapLootX.length; ly++) {
                    net.minecraft.block.BlockState block = client.world.getBlockState(
                            new net.minecraft.util.math.BlockPos(lx, ly, lz));
                    if (block.isOf(net.minecraft.block.Blocks.CHEST)
                            || block.isOf(net.minecraft.block.Blocks.TRAPPED_CHEST)
                            || block.isOf(net.minecraft.block.Blocks.ENDER_CHEST)
                            || block.isOf(net.minecraft.block.Blocks.BARREL)) {
                        minimapLootX[minimapLootCount] = lx;
                        minimapLootY[minimapLootCount] = ly;
                        minimapLootZ[minimapLootCount] = lz;
                        minimapLootCount++;
                    }
                }
            }
        }

        // Сканируем руды только в ограниченной области загруженного чанка.
        minimapOreCount = 0;
        for (int ox = lootMinX; ox <= lootMaxX && minimapOreCount < minimapOreX.length; ox++) {
            for (int oz = lootMinZ; oz <= lootMaxZ && minimapOreCount < minimapOreX.length; oz++) {
                for (int oy = Math.max(client.world.getBottomY(), client.player.getBlockY() - 16);
                        oy <= client.player.getBlockY() + 16 && minimapOreCount < minimapOreX.length; oy++) {
                    net.minecraft.block.BlockState oreState = client.world.getBlockState(
                            new net.minecraft.util.math.BlockPos(ox, oy, oz));
                    String oreId = net.minecraft.registry.Registries.BLOCK.getId(oreState.getBlock()).getPath();
                    if (oreId.endsWith("_ore") || oreId.equals("ancient_debris")) {
                        int color = 0xFFB0B0B0;
                        if (oreId.contains("diamond")) color = 0xFF55E6E8;
                        else if (oreId.contains("emerald")) color = 0xFF45D66B;
                        else if (oreId.contains("gold")) color = 0xFFFFD34E;
                        else if (oreId.contains("redstone")) color = 0xFFFF5555;
                        else if (oreId.contains("lapis")) color = 0xFF557BFF;
                        else if (oreId.contains("copper")) color = 0xFFE58B55;
                        else if (oreId.equals("ancient_debris")) color = 0xFF9B6A55;
                        else if (oreId.contains("coal")) color = 0xFF777777;
                        minimapOreX[minimapOreCount] = ox;
                        minimapOreY[minimapOreCount] = oy;
                        minimapOreZ[minimapOreCount] = oz;
                        minimapOreColor[minimapOreCount] = color;
                        minimapOreCount++;
                    }
                }
            }
        }

        int cells = 25;
        for (int gx = 0; gx < cells; gx++) for (int gz = 0; gz < cells; gz++) {
            int bx = (int)Math.floor(client.player.getX() + (gx - cells / 2.0) * (range * 2 / cells));
            int bz = (int)Math.floor(client.player.getZ() + (gz - cells / 2.0) * (range * 2 / cells));
            int topY = client.world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, bx, bz);
            net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(
                    bx, Math.max(client.world.getBottomY(), topY - 1), bz);
            net.minecraft.block.BlockState surface = client.world.getBlockState(pos);
            int rgb = surface.getMapColor(client.world, pos).color;
            // Проверяем огонь и костры над поверхностью, чтобы отметить их на мини-карте.
            boolean campfireNearby = false;
            boolean fireNearby = false;
            for (int fireY = Math.max(client.world.getBottomY(), topY);
                    fireY <= topY + 3; fireY++) {
                net.minecraft.block.BlockState hazard = client.world.getBlockState(
                        new net.minecraft.util.math.BlockPos(bx, fireY, bz));
                if (hazard.isOf(net.minecraft.block.Blocks.CAMPFIRE)
                        || hazard.isOf(net.minecraft.block.Blocks.SOUL_CAMPFIRE)) {
                    campfireNearby = true;
                    break;
                }
                if (hazard.isOf(net.minecraft.block.Blocks.FIRE)
                        || hazard.isOf(net.minecraft.block.Blocks.SOUL_FIRE)) {
                    fireNearby = true;
                }
            }
            // Оттеняем поверхность по высоте: возвышенности светлее, низины темнее.
            int heightShade = Math.max(135, Math.min(255,
                    205 + (int)Math.round((topY - client.player.getY()) * 4.0)));
            if (campfireNearby) {
                // Костры выделяем золотистым цветом.
                rgb = (255 << 16) | (170 << 8) | 45;
            } else if (fireNearby) {
                // Обычный и душевный огонь выделяем красным.
                rgb = (245 << 16) | (65 << 8) | 35;
            } else if (surface.isOf(net.minecraft.block.Blocks.LAVA)) {
                // Лава выделяется ярким оранжево-красным цветом.
                int lavaShade = Math.max(150, Math.min(255, heightShade + 35));
                rgb = (255 << 16) | (Math.max(55, lavaShade / 3) << 8) | 12;
            } else if (surface.isOf(net.minecraft.block.Blocks.MAGMA_BLOCK)) {
                // Магмовые блоки отмечаем более тёмным оранжевым.
                rgb = (190 << 16) | (75 << 8) | 18;
            } else if (!surface.getFluidState().isEmpty()) {
                // Вода и другие жидкости получают отдельный синий оттенок.
                int blueShade = Math.max(145, Math.min(255, heightShade + 15));
                rgb = (35 << 16) | (105 << 8) | blueShade;
            } else if (surface.isIn(BlockTags.LEAVES)) {
                // Кроны деревьев выделяем насыщенным зелёным, чтобы лес был заметен на карте.
                int greenShade = Math.max(105, Math.min(190, heightShade * 3 / 4));
                rgb = (35 << 16) | (greenShade << 8) | 55;
            } else if (isMinimapVegetation(surface)) {
                // Низкая растительность отличается от травяного блока и крон деревьев.
                int greenShade = Math.max(125, Math.min(205, heightShade * 4 / 5));
                rgb = (92 << 16) | (greenShade << 8) | 48;
            } else if (rgb != 0) {
                int red = ((rgb >> 16) & 255) * heightShade / 255;
                int green = ((rgb >> 8) & 255) * heightShade / 255;
                int blue = (rgb & 255) * heightShade / 255;
                rgb = (red << 16) | (green << 8) | blue;
            }
            int cacheIndex = gx * cells + gz;
            minimapTerrainCache[cacheIndex] = rgb == 0 ? 0x403B50 : rgb;
            minimapHeightCache[cacheIndex] = topY;
        }
        minimapCacheWorld = client.world;
        minimapCacheCenterX = centerX;
        minimapCacheCenterZ = centerZ;
        minimapCacheWorldTime = worldTime;
    }

    /** Возвращает настоящий скин-череп игрока для мини-карты. */
    private static ItemStack minimapPlayerHead(PlayerEntity player) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponentTypes.PROFILE,
                net.minecraft.component.type.ProfileComponent.ofStatic(player.getGameProfile()));
        return head;
    }

    /**
     * Рисует самого моба через его ванильный EntityRenderer.
     * Благодаря этому используются настоящие модель, текстура и вариант существа
     * (например, окрас овцы или вариант волка), а не универсальная голова зомби.
     */
    private static void drawMinimapMob(DrawContext context, MinecraftClient client,
                                       LivingEntity entity, int x, int y) {
        try {
            var renderer = client.getEntityRenderDispatcher().getRenderer(entity);
            var state = renderer.getAndUpdateRenderState(entity, 1.0F);
            if (state instanceof LivingEntityRenderState livingState) {
                // Поворачиваем портрет к игроку, не меняя реальное направление моба в мире.
                livingState.bodyYaw = 180.0F;
                livingState.relativeHeadYaw = 0.0F;
                livingState.pitch = 0.0F;
            }

            // Масштаб подбирается по ширине существа. Положение смещает верхнюю
            // часть модели в центр окна, чтобы значок показывал морду/голову.
            float iconScale = Math.max(18.0F, Math.min(36.0F,
                    14.0F / Math.max(0.4F, entity.getWidth() * 0.7F)));
            Vector3f translation = new Vector3f(0.0F, entity.getHeight() * 0.78F, 0.0F);
            Quaternionf rotation = new Quaternionf().rotationZ((float) Math.PI);
            Quaternionf camera = new Quaternionf().rotationX((float) Math.toRadians(10.0));
            context.addEntity(state, iconScale, translation, rotation, camera,
                    x, y, x + 16, y + 16);
        } catch (RuntimeException exception) {
            // Не подменяем неизвестного моба головой зомби, если его renderer
            // не поддерживает предпросмотр: показываем короткую метку существа.
            String name = entity.getName().getString();
            String mark = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            context.drawCenteredTextWithShadow(client.textRenderer, mark,
                    x + 8, y + 4, 0xFFFFFFFF);
        }
    }

    /** Мини-карта местности с головами игроков и существ. */
    private static void minimap(DrawContext context, MinecraftClient client, Config config) {
        if (!config.minimap || client.world == null || client.player == null || client.currentScreen != null) return;
        int size = switch (Math.floorMod(config.minimapSize, 3)) { case 0 -> 112; case 2 -> 164; default -> 136; };
        int x = context.getScaledWindowWidth() - size - 12, y = 12;
        int cx = x + size / 2;
        double[] zoomRanges = {16.0, 24.0, 32.0, 40.0, 52.0, 64.0, 80.0};
        double range = zoomRanges[Math.floorMod(config.minimapZoom, zoomRanges.length)];
        int mapSize = size - 26, mapX = cx - mapSize / 2, mapY = y + 18;
        int cy = mapY + mapSize / 2;
        // Нижняя полоса оставляет место для точных координат игрока.
        Hud.pill(context, x - 3, y - 3, size + 6, size + 19, 0xE0180D2B);
        Hud.pill(context, x - 1, y - 1, size + 2, size + 15, 0xFF7650D8);
        context.fill(x, y, x + size, y + size + 13, 0xF0181428);
        // Неоновая рамка Aura: тонкий верхний блик и угловые акценты.
        context.fill(x + 5, y, x + size - 5, y + 1, 0xBFAF8CFF);
        context.fill(x + 5, y + size + 12, x + size - 5, y + size + 13, 0x806F4ACB);
        context.fill(x, y + 5, x + 1, y + size + 8, 0x806F4ACB);
        context.fill(x + size - 1, y + 5, x + size, y + size + 8, 0x806F4ACB);
        context.fill(x + 2, y + 2, x + 9, y + 3, 0xFFFFC6F5);
        context.fill(x + 2, y + 2, x + 3, y + 9, 0xFFFFC6F5);
        context.fill(x + size - 9, y + 2, x + size - 2, y + 3, 0xFF9B7BFF);
        context.fill(x + size - 3, y + 2, x + size - 2, y + 9, 0xFF9B7BFF);
        context.drawTextWithShadow(client.textRenderer, "AURA MAP", x + 7, y + 5, 0xFFE5D8FF);
        context.drawTextWithShadow(client.textRenderer, Math.round(range) + "m", x + size - 29, y + 5, 0xFFBFADEB);
        // Компас показывает направление взгляда игрока относительно сторон света.
        String facing = switch (client.player.getHorizontalFacing()) {
            case NORTH -> "СЕВЕР";
            case SOUTH -> "ЮГ";
            case EAST -> "ВОСТОК";
            case WEST -> "ЗАПАД";
            default -> "—";
        };
        int compassWidth = client.textRenderer.getWidth(facing);
        context.drawTextWithShadow(client.textRenderer, facing,
                cx - compassWidth / 2, mapY - 10, 0xFFFFD98A);
        String coordinates = "X " + client.player.getBlockX()
                + "  Y " + client.player.getBlockY()
                + "  Z " + client.player.getBlockZ();
        int coordinatesWidth = client.textRenderer.getWidth(coordinates);
        context.drawTextWithShadow(client.textRenderer, coordinates,
                cx - coordinatesWidth / 2, y + size + 3, 0xFFE5D8FF);

        double yaw = Math.toRadians(client.player.getYaw());
        double sin = Math.sin(yaw), cos = Math.cos(yaw);

        // Под землёй показываем глубину относительно поверхности над игроком.
        int surfaceY = client.world.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE,
                client.player.getBlockX(), client.player.getBlockZ());
        int undergroundDepth = Math.max(0, surfaceY - client.player.getBlockY());
        if (undergroundDepth >= 3) {
            String depthLabel = "ПОД ЗЕМЛЁЙ · " + undergroundDepth + "м";
            int depthWidth = client.textRenderer.getWidth(depthLabel);
            context.drawTextWithShadow(client.textRenderer, depthLabel,
                    cx - depthWidth / 2, y + size + 12, 0xFFC9A7FF);

            // Ищем естественную пещерную пустоту только в пределах текущего чанка,
            // чтобы не запрашивать соседние незагруженные чанки.
            int chunkMinX = (client.player.getBlockX() >> 4) << 4;
            int chunkMinZ = (client.player.getBlockZ() >> 4) << 4;
            int minX = Math.max(chunkMinX, client.player.getBlockX() - 4);
            int maxX = Math.min(chunkMinX + 15, client.player.getBlockX() + 4);
            int minZ = Math.max(chunkMinZ, client.player.getBlockZ() - 4);
            int maxZ = Math.min(chunkMinZ + 15, client.player.getBlockZ() + 4);
            int caveX = Integer.MIN_VALUE;
            int caveZ = Integer.MIN_VALUE;
            int nearestCaveDistance = Integer.MAX_VALUE;
            for (int bx = minX; bx <= maxX; bx++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    for (int by = Math.max(client.world.getBottomY(), client.player.getBlockY() - 5);
                            by <= client.player.getBlockY() + 2; by++) {
                        if (client.world.getBlockState(new net.minecraft.util.math.BlockPos(bx, by, bz))
                                .isOf(net.minecraft.block.Blocks.CAVE_AIR)) {
                            int dx = bx - client.player.getBlockX();
                            int dz = bz - client.player.getBlockZ();
                            int distanceSquared = dx * dx + dz * dz;
                            if (distanceSquared < nearestCaveDistance) {
                                nearestCaveDistance = distanceSquared;
                                caveX = bx;
                                caveZ = bz;
                            }
                            break;
                        }
                    }
                }
            }
            if (caveX != Integer.MIN_VALUE) {
                double caveDx = caveX + 0.5 - client.player.getX();
                double caveDz = caveZ + 0.5 - client.player.getZ();
                double caveForward = -caveDx * sin + caveDz * cos;
                double caveSide = caveDx * cos + caveDz * sin;
                int caveMapX = cx + (int)Math.round(caveSide / range * (mapSize / 2.0 - 4));
                int caveMapY = cy - (int)Math.round(caveForward / range * (mapSize / 2.0 - 4));
                String caveLabel = "ПЕЩЕРА РЯДОМ";
                int caveWidth = client.textRenderer.getWidth(caveLabel);
                context.drawTextWithShadow(client.textRenderer, caveLabel,
                        cx - caveWidth / 2, y + size + 21, 0xFF9FE7FF);
                // Голубой маркер показывает направление к ближайшему найденному участку cave air.
                context.fill(caveMapX - 3, caveMapY - 3, caveMapX + 4, caveMapY + 4, 0xFF9FE7FF);
                context.fill(caveMapX - 1, caveMapY - 1, caveMapX + 2, caveMapY + 2, 0xFF26304A);
            }
        }

        // Поверхность обновляется по таймеру/перемещению, а не на каждом кадре.
        int cells = 25, cell = Math.max(2, mapSize / cells);
        refreshMinimapTerrain(client, range);
        for (int gx = 0; gx < cells; gx++) for (int gz = 0; gz < cells; gz++) {
            int px = mapX + gx * mapSize / cells, py = mapY + gz * mapSize / cells;
            int rgb = minimapTerrainCache[gx * cells + gz];
            context.fill(px, py, px + cell, py + cell, 0xFF000000 | (rgb & 0xFFFFFF));

            // Линии высот помогают замечать склоны и резкие перепады рельефа.
            int height = minimapHeightCache[gx * cells + gz];
            if (gx > 0 && Math.abs(height - minimapHeightCache[(gx - 1) * cells + gz]) >= 4) {
                context.fill(px, py, px + 1, py + cell, 0x997E75B8);
            }
            if (gz > 0 && Math.abs(height - minimapHeightCache[gx * cells + gz - 1]) >= 4) {
                context.fill(px, py, px + cell, py + 1, 0x997E75B8);
            }

            // Подсвечиваем береговую линию, чтобы границы воды были заметнее.
            boolean water = ((rgb >> 16) & 255) == 35 && ((rgb >> 8) & 255) == 105;
            if (water) {
                boolean touchesLand = false;
                if (gx > 0) {
                    int neighbor = minimapTerrainCache[(gx - 1) * cells + gz];
                    touchesLand |= !(((neighbor >> 16) & 255) == 35 && ((neighbor >> 8) & 255) == 105);
                }
                if (gx + 1 < cells) {
                    int neighbor = minimapTerrainCache[(gx + 1) * cells + gz];
                    touchesLand |= !(((neighbor >> 16) & 255) == 35 && ((neighbor >> 8) & 255) == 105);
                }
                if (gz > 0) {
                    int neighbor = minimapTerrainCache[gx * cells + gz - 1];
                    touchesLand |= !(((neighbor >> 16) & 255) == 35 && ((neighbor >> 8) & 255) == 105);
                }
                if (gz + 1 < cells) {
                    int neighbor = minimapTerrainCache[gx * cells + gz + 1];
                    touchesLand |= !(((neighbor >> 16) & 255) == 35 && ((neighbor >> 8) & 255) == 105);
                }
                if (touchesLand) context.fill(px, py, px + cell, py + cell, 0xFF75DDF5);
            }
        }
        context.fill(cx, mapY, cx + 1, mapY + mapSize, 0x554B4270);
        context.fill(mapX, cy, mapX + mapSize, cy + 1, 0x554B4270);

        // Компактная легенда значков поверх нижнего края карты.
        int legendY = mapY + mapSize - 10;
        context.fill(mapX + 2, legendY - 2, mapX + mapSize - 2, legendY + 8, 0xC0181028);
        context.fill(mapX + 5, legendY, mapX + 9, legendY + 4, 0xFFFFC04C);
        context.drawText(client.textRenderer, "С", mapX + 11, legendY - 2, 0xFFFFFFFF, true);
        context.fill(mapX + 23, legendY, mapX + 27, legendY + 4, 0xFF55E6E8);
        context.drawText(client.textRenderer, "Р", mapX + 29, legendY - 2, 0xFFFFFFFF, true);
        context.fill(mapX + 41, legendY, mapX + 45, legendY + 4, 0xFFF54523);
        context.drawText(client.textRenderer, "О", mapX + 47, legendY - 2, 0xFFFFFFFF, true);
        context.fill(mapX + 59, legendY, mapX + 63, legendY + 4, 0xFF9FE7FF);
        context.drawText(client.textRenderer, "П", mapX + 65, legendY - 2, 0xFFFFFFFF, true);
        context.drawText(client.textRenderer, "↑ выше  ↓ ниже", mapX + 81, legendY - 2, 0xFFE5D8FF, true);


        // Контейнеры показываем золотыми значками; вертикальная разница не скрывает найденный объект.
        for (int i = 0; i < minimapLootCount; i++) {
            double dx = minimapLootX[i] + 0.5 - client.player.getX();
            double dz = minimapLootZ[i] + 0.5 - client.player.getZ();
            if (Math.hypot(dx, dz) > range) continue;
            double forward = -dx * sin + dz * cos;
            double side = dx * cos + dz * sin;
            int lootX = cx + (int)Math.round(side / range * (mapSize / 2.0 - 4));
            int lootY = cy - (int)Math.round(forward / range * (mapSize / 2.0 - 4));
            context.fill(lootX - 3, lootY - 3, lootX + 4, lootY + 4, 0xFFFFC04C);
            context.fill(lootX - 1, lootY - 1, lootX + 2, lootY + 2, 0xFF493018);
            int lootHeight = minimapLootY[i] - client.player.getBlockY();
            if (lootHeight > 2) context.drawText(client.textRenderer, "↑", lootX + 4, lootY - 9, 0xFF8CFFB0, true);
            else if (lootHeight < -2) context.drawText(client.textRenderer, "↓", lootX + 4, lootY - 9, 0xFFFFC078, true);
        }

        // Руды отмечаются цветом соответствующего ресурса.
        for (int i = 0; i < minimapOreCount; i++) {
            double dx = minimapOreX[i] + 0.5 - client.player.getX();
            double dz = minimapOreZ[i] + 0.5 - client.player.getZ();
            if (Math.hypot(dx, dz) > range) continue;
            double forward = -dx * sin + dz * cos;
            double side = dx * cos + dz * sin;
            int oreX = cx + (int)Math.round(side / range * (mapSize / 2.0 - 4));
            int oreY = cy - (int)Math.round(forward / range * (mapSize / 2.0 - 4));
            context.fill(oreX - 2, oreY - 2, oreX + 3, oreY + 3, minimapOreColor[i]);
            int oreHeight = minimapOreY[i] - client.player.getBlockY();
            if (oreHeight > 2) context.drawText(client.textRenderer, "↑", oreX + 3, oreY - 9, 0xFF8CFFB0, true);
            else if (oreHeight < -2) context.drawText(client.textRenderer, "↓", oreX + 3, oreY - 9, 0xFFFFC078, true);
        }

        // Пользовательские метки: отображаем только те, что попадают в радиус мини-карты.
        if (config.marks && config.markList != null) {
            for (Config.Mark mark : config.markList) {
                if (mark == null) continue;
                double dx = mark.x - client.player.getX();
                double dz = mark.z - client.player.getZ();
                if (Math.hypot(dx, dz) > range) continue;
                double forward = -dx * sin + dz * cos;
                double side = dx * cos + dz * sin;
                int markX = cx + (int)Math.round(side / range * (mapSize / 2.0 - 4));
                int markY = cy - (int)Math.round(forward / range * (mapSize / 2.0 - 4));
                // Цвет и короткий символ показывают тип сохранённой точки.
                int markColor = Marks.color(mark);
                context.fill(markX - 5, markY - 5, markX + 6, markY + 6, markColor);
                context.fill(markX - 3, markY - 3, markX + 4, markY + 4, 0xFF3A2448);
                String symbol = Marks.iconSymbol(mark);
                context.drawCenteredTextWithShadow(client.textRenderer, symbol, markX, markY - 3, 0xFFFFFFFF);
                String markName = mark.name == null || mark.name.isBlank() ? "Метка" : mark.name;
                if (markName.length() > 12) markName = markName.substring(0, 12);
                int labelWidth = client.textRenderer.getWidth(markName);
                int labelX = Math.max(mapX + 2, Math.min(mapX + mapSize - labelWidth - 2, markX + 6));
                int labelY = Math.max(mapY + 1, Math.min(mapY + mapSize - 9, markY - 4));
                context.fill(labelX - 1, labelY - 1, labelX + labelWidth + 1, labelY + 8, 0xC0181028);
                context.drawText(client.textRenderer, markName, labelX, labelY, markColor, true);
            }
        }

        List<net.minecraft.entity.Entity> nearby = new ArrayList<>();
        if (config.minimapEntities) {
            List<int[]> minimapLabelBounds = new ArrayList<>();
            for (net.minecraft.entity.Entity entity : client.world.getEntities()) {
                if (entity == client.player || entity.isRemoved()) continue;
                if (!(entity instanceof net.minecraft.entity.LivingEntity)) continue;
                if (entity instanceof PlayerEntity && !config.minimapPlayers) continue;
                if (entity instanceof net.minecraft.entity.mob.HostileEntity && !config.minimapHostile) continue;
                if (!(entity instanceof PlayerEntity)
                        && !(entity instanceof net.minecraft.entity.mob.HostileEntity)
                        && !config.minimapPassive) continue;
                double dx = entity.getX() - client.player.getX(), dz = entity.getZ() - client.player.getZ();
                if (Math.sqrt(dx * dx + dz * dz) <= range) nearby.add(entity);
            }
            nearby.sort((a, b) -> Double.compare(b.squaredDistanceTo(client.player), a.squaredDistanceTo(client.player)));
            for (net.minecraft.entity.Entity entity : nearby) {
                double dx = entity.getX() - client.player.getX(), dz = entity.getZ() - client.player.getZ();
                double forward = -dx * sin + dz * cos, side = dx * cos + dz * sin;
                int px = cx + (int)Math.round(side / range * (mapSize / 2.0 - 4));
                int py = cy - (int)Math.round(forward / range * (mapSize / 2.0 - 4));
                // Разные цвета сразу показывают тип сущности; друзья выделены ярче.
                boolean playerEntity = entity instanceof PlayerEntity;
                boolean friend = entity instanceof PlayerEntity player
                        && Friends.isFriend(player.getGameProfile().name());
                boolean hostile = entity instanceof net.minecraft.entity.mob.HostileEntity;
                int markerColor = friend ? 0xFF55DFFF
                        : playerEntity ? 0xFF65BFFF
                        : hostile ? 0xFFFF6868 : 0xFF70D99A;
                context.fill(px - 10, py - 10, px + 10, py + 10,
                        friend ? 0x5055DFFF : 0x30303030);
                context.fill(px - 9, py - 9, px + 9, py + 9, markerColor);
                context.fill(px - 8, py - 8, px + 8, py + 8, 0xF0181028);
                if (entity instanceof PlayerEntity player) {
                    context.drawItem(minimapPlayerHead(player), px - 8, py - 8);
                } else {
                    drawMinimapMob(context, client, (LivingEntity) entity, px - 8, py - 8);
                }

                // Имя сущности вместе с расстоянием помогает сразу понять, кто отмечен на карте.
                int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
                String entityName = entity instanceof PlayerEntity player
                        ? player.getGameProfile().name() : entity.getName().getString();
                if (entityName.length() > 12) entityName = entityName.substring(0, 11) + "…";
                String distanceLabel = (friend ? "★ " : "") + entityName + " · " + distance + "m";
                int labelWidth = client.textRenderer.getWidth(distanceLabel);
                int labelX = px + 10, labelY = py + 3;
                int[][] labelSpots = {
                        {px + 10, py + 3}, {px - labelWidth - 12, py + 3},
                        {px - labelWidth / 2, py + 12}, {px - labelWidth / 2, py - 16}
                };
                // Подписи стараемся разводить, чтобы соседние цели оставались читаемыми.
                for (int[] spot : labelSpots) {
                    int left = spot[0], top = spot[1];
                    boolean overlaps = false;
                    for (int[] used : minimapLabelBounds) {
                        if (left < used[2] && left + labelWidth + 3 > used[0]
                                && top < used[3] && top + 10 > used[1]) {
                            overlaps = true;
                            break;
                        }
                    }
                    if (!overlaps) {
                        labelX = left;
                        labelY = top;
                        break;
                    }
                }
                minimapLabelBounds.add(new int[]{labelX, labelY, labelX + labelWidth + 3, labelY + 10});
                context.fill(labelX - 1, labelY - 1, labelX + labelWidth + 2, labelY + 9,
                        friend ? 0xD0183545 : 0xB0181028);
                context.drawText(client.textRenderer, distanceLabel, labelX, labelY,
                        friend ? 0xFF8CEBFF : 0xFFE5D8FF, true);

                // Показываем вертикальное положение существа относительно игрока.
                double heightDifference = entity.getY() - client.player.getY();
                if (heightDifference > 2.0) {
                    context.drawText(client.textRenderer, "↑", px + 7, py - 9, 0xFF8CFFB0, true);
                } else if (heightDifference < -2.0) {
                    context.drawText(client.textRenderer, "↓", px + 7, py - 9, 0xFFFFC078, true);
                }
            }
        }
        // Треугольник игрока: верх карты всегда соответствует направлению взгляда.
        context.fill(cx, cy - 6, cx + 1, cy - 5, 0xFFFFFFFF);
        context.fill(cx - 1, cy - 4, cx + 2, cy - 3, 0xFFFFFFFF);
        context.fill(cx - 2, cy - 2, cx + 3, cy - 1, 0xFFFFFFFF);
        context.fill(cx - 3, cy, cx + 4, cy + 3, 0xFFFFFFFF);
        context.fill(cx - 2, cy + 3, cx + 3, cy + 5, 0xFFFFFFFF);
        context.fill(cx - 1, cy + 5, cx + 2, cy + 6, 0xFFFFFFFF);

        // Мини-карта показывает сами головы; старую текстовую легенду и список имён убрали,
        // чтобы они не закрывали карту и не дублировали изображения сущностей.
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Config config = AuraClient.config;
        for (String id : ELEMENTS) {
            Config.Pos pos = position(id);
            float scale = Math.max(10, Math.min(100, pos.scale)) / 100f;
            int targetX = (int) (pos.x * context.getScaledWindowWidth());
            int targetY = (int) (pos.y * context.getScaledWindowHeight());
            int[] animated = animatedPosition(id, targetX, targetY, AuraClient.config.smoothHud);
            int x = animated[0];
            int y = animated[1];
            context.getMatrices().pushMatrix();
            context.getMatrices().translate((float) x, (float) y);
            context.getMatrices().scale(scale, scale);
            int[] size = switch (id) {
                case "info" -> info(context, client, config);
                case "keys" -> keys(context, client, config);
                case "armor" -> armor(context, client, config);
                case "items" -> items(context, client, config);
                default -> effects(context, client, config);
            };
            if (editing && size[1] == 0) {
                size = new int[]{70, 16};
                context.fill(0, 0, 70, 16, panelColor());
                context.drawTextWithShadow(client.textRenderer, id, 4, 4, WHITE);
            }
            context.getMatrices().popMatrix();
            BOUNDS.put(id, new int[]{x, y, Math.max(8, (int) (size[0] * scale)), Math.max(size[1] > 0 ? 4 : 0, (int) (size[1] * scale))});
        }
        center(context, client, config);
        minimap(context, client, config);
    }

    private static int[] info(DrawContext context, MinecraftClient client, Config config) {
        List<String> lines = new ArrayList<>();
        if (config.fps) lines.add("FPS: " + client.getCurrentFps());
        if (config.coords) {
            lines.add(String.format("XYZ: %.0f %.0f %.0f",
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        }
        if (config.directionHud) {
            String[] directions = {"Юг", "Запад", "Север", "Восток"};
            int index = Math.floorMod((int) Math.floor(client.player.getYaw() / 90.0f + 0.5f), 4);
            lines.add("Направление: " + directions[index]);
        }
        if (config.biomeHud && client.world != null) {
            String biome = client.world.getBiome(client.player.getBlockPos()).getKey()
                    .map(key -> key.getValue().getPath())
                    .orElse("неизвестно");
            lines.add("Биом: " + biome.replace('_', ' '));
        }
        if (config.vitalsHud) {
            float health = client.player.getHealth();
            float maxHealth = client.player.getMaxHealth();
            int hunger = client.player.getHungerManager().getFoodLevel();
            lines.add(String.format("Здоровье: %.1f/%.0f", health, maxHealth));
            lines.add("Голод: " + hunger + "/20");
        }
        if (config.ping && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) lines.add("Пинг: " + entry.getLatency() + " мс");
        }
        if (config.lightLevel && client.world != null) {
            lines.add("Свет блоков: " + client.world.getLightLevel(LightType.BLOCK, client.player.getBlockPos()));
            lines.add("Свет неба: " + client.world.getLightLevel(LightType.SKY, client.player.getBlockPos()));
        }
        if (config.friends) {
            String online = Friends.online(client);
            if (online != null) lines.add("Друзья здесь: " + online);
        }
        int y = 2;
        int width = 0;
        for (String text : lines) {
            int separator = text.indexOf(':');
            String label = separator >= 0 ? text.substring(0, separator + 1) : text;
            String value = separator >= 0 ? text.substring(separator + 1).trim() : "";
            int labelWidth = client.textRenderer.getWidth(label);
            int valueWidth = value.isEmpty() ? 0 : client.textRenderer.getWidth(value);
            int w = labelWidth + valueWidth + (value.isEmpty() ? 10 : 13);
            hudPanel(context, 0, y - 2, w, 13, panelColor());
            int accent = text.startsWith("Здоровье") ? 0xFFFF7777
                    : text.startsWith("Голод") ? 0xFFFFB45E
                    : text.startsWith("Пинг") ? 0xFF65DFA5
                    : text.startsWith("FPS") ? 0xFF75D9FF
                    : 0xFFAA8BFF;
            context.fill(2, y + 2, 4, y + 8, accent);
            context.drawTextWithShadow(client.textRenderer, label, 7, y, WHITE);
            if (!value.isEmpty()) {
                context.drawTextWithShadow(client.textRenderer, value, 7 + labelWidth + 4, y, accent);
            }
            width = Math.max(width, w);
            y += 15;
        }
        return new int[]{width, lines.isEmpty() ? 0 : y - 5};
    }

    private static int[] keys(DrawContext context, MinecraftClient client, Config config) {
        if (!config.keys) return new int[]{0, 0};
        return KeyViz.draw(context, client);
    }

    private static int mixColor(int first, int second, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(((first >> 16) & 255) * (1.0f - t) + ((second >> 16) & 255) * t);
        int g = Math.round(((first >> 8) & 255) * (1.0f - t) + ((second >> 8) & 255) * t);
        int b = Math.round((first & 255) * (1.0f - t) + (second & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int[] armor(DrawContext context, MinecraftClient client, Config config) {
        int y = 0;
        if (config.armor) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = client.player.getEquippedStack(slot);
                if (stack.isEmpty()) continue;
                hudPanel(context, -2, y - 1, 46, 18, 0xA0181028);
                context.drawItem(stack, 0, y);
                if (stack.getMaxDamage() > 0) {
                    int remaining = stack.getMaxDamage() - stack.getDamage();
                    String left = String.valueOf(remaining);
                    context.drawTextWithShadow(client.textRenderer, left, 20, y + 2,
                            remaining * 4 < stack.getMaxDamage() ? 0xFFFF7777 : WHITE);
                    int barWidth = 22;
                    int filled = Math.max(0, Math.min(barWidth,
                            (int) Math.round(barWidth * remaining / (double) stack.getMaxDamage())));
                    int[] armorColors = {0xFF8D70FF, 0xFFFF5555, 0xFF4C9DFF, 0xFF35D18A, 0xFFFFC04C, 0xFFB45CFF};
                    int firstColor = armorColors[Math.floorMod(config.armorColor, armorColors.length)];
                    int secondColor = armorColors[Math.floorMod(config.armorColor2, armorColors.length)];
                    context.fill(20, y + 13, 20 + barWidth, y + 15, 0xFF382B4A);
                    if (filled > 0) {
                        for (int px = 0; px < filled; px++) {
                            float blend = config.armorGradient && filled > 1 ? px / (float) (filled - 1) : 0.0f;
                            int barColor = config.armorColorOn
                                    ? mixColor(firstColor, secondColor, blend)
                                    : (remaining * 4 < stack.getMaxDamage() ? 0xFFFF5555 : 0xFF8D70FF);
                            if (config.armorShimmer && config.armorColorOn) {
                                int shimmerX = (int) ((System.currentTimeMillis() / 90L) % (barWidth + 8)) - 4;
                                if (Math.abs(px - shimmerX) <= 1) barColor = mixColor(barColor, 0xFFFFFFFF, 0.72f);
                            }
                            context.fill(20 + px, y + 13, 21 + px, y + 15, barColor);
                        }
                    }
                } else {
                    context.drawTextWithShadow(client.textRenderer, "∞", 20, y + 4, 0xFFD8C7FF);
                }
                y += 20;
            }
        }
        return new int[]{y == 0 ? 0 : 46, y};
    }


    /** Мягкое косметическое кольцо вокруг прицела; не меняет механику игры. */
    private static void auraPulse(DrawContext context, MinecraftClient client, Config config) {
        if (!config.auraPulse) return;
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;
        double phase = (System.currentTimeMillis() % 1800L) / 1800.0 * Math.PI * 2.0;
        int strength = Math.max(1, Math.min(3, config.auraPulseStrength));
        int radius = 13 + (int) Math.round((Math.sin(phase) + 1.0) * (2 + strength));
        int alpha = 45 + strength * 24;
        int color = (alpha << 24) | (crosshairColor() & 0x00FFFFFF);
        for (int angle = 0; angle < 360; angle += 3) {
            double radians = Math.toRadians(angle);
            int x = cx + (int) Math.round(Math.cos(radians) * radius);
            int y = cy + (int) Math.round(Math.sin(radians) * radius);
            context.fill(x, y, x + 2, y + 2, color);
        }
    }

    private static int[] items(DrawContext context, MinecraftClient client, Config config) {
        int y = 0;
        if (config.items) {
            Item[] watched = {Items.TOTEM_OF_UNDYING, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE,
                    Items.ENDER_PEARL, Items.ARROW};
            for (Item item : watched) {
                int count = client.player.getInventory().count(item);
                if (count == 0) continue;
                hudPanel(context, -2, y - 1, 42, 18, 0xA0181028);
                context.drawItem(new ItemStack(item), 0, y);
                String countText = String.valueOf(count);
                int textX = Math.max(20, 38 - client.textRenderer.getWidth(countText));
                context.drawTextWithShadow(client.textRenderer, countText, textX, y + 5,
                        count <= 2 ? 0xFFFFC078 : WHITE);
                y += 20;
            }
        }
        return new int[]{y == 0 ? 0 : 42, y};
    }

    private static int[] effects(DrawContext context, MinecraftClient client, Config config) {
        int y = 2;
        int width = 0;
        if (config.effects) {
            for (StatusEffectInstance effect : client.player.getStatusEffects()) {
                String name = effect.getEffectType().value().getName().getString();
                String level = " " + (effect.getAmplifier() + 1);
                String time = effect.isInfinite() ? "∞"
                        : String.format("%d:%02d", effect.getDuration() / 1200, effect.getDuration() / 20 % 60);
                int nameWidth = client.textRenderer.getWidth(name + level);
                int timeWidth = client.textRenderer.getWidth(time);
                int w = nameWidth + timeWidth + 16;
                boolean expiring = !effect.isInfinite() && effect.getDuration() <= 200;
                int accent = expiring ? 0xFFFF7777 : (effect.isInfinite() ? 0xFF65DFA5 : 0xFFAA8BFF);
                hudPanel(context, 0, y - 2, w, 13, panelColor());
                context.fill(2, y + 2, 4, y + 8, accent);
                context.drawTextWithShadow(client.textRenderer, name + level, 7, y, WHITE);
                context.drawTextWithShadow(client.textRenderer, time, w - timeWidth - 3, y,
                        expiring ? 0xFFFF9292 : 0xFFD8C7FF);
                width = Math.max(width, w);
                y += 15;
            }
        }
        return new int[]{width, width == 0 ? 0 : y - 5};
    }

    /** То, что привязано к центру экрана и хотбару. */
    private static void center(DrawContext context, MinecraftClient client, Config config) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        Island.top(context, client);
        Island.target(context, client);
        Addons.render(context, client);
        Island.nearby(context, client);
        int panelY = 28;
        panelY += Island.potions(context, client, 6, panelY);
        Island.hotkeys(context, client, 6, panelY);
        Marks.hud(context, client);
        Marks.healthTags(context, client);
        auraPulse(context, client, config);
        int x = width / 2 + 10;
        int y = height - 52;
        float saturation = client.player.getHungerManager().getSaturationLevel();
        if (config.saturation) {
            pill(context, x, y, 81, 3, panelColor());
            pill(context, x, y, (int) (81 * Math.min(saturation, 20f) / 20f), 3, 0xFFFFC928);
            context.drawTextWithShadow(client.textRenderer, String.format("%.1f", saturation), x + 85, y - 3, 0xFFFFD95A);
        }
        FoodComponent food = client.player.getMainHandStack().get(DataComponentTypes.FOOD);
        if (config.foodPreview && food != null) {
            String text = String.format("+%d голод, +%.1f насыщ.", food.nutrition(), food.saturation());
            context.drawCenteredTextWithShadow(client.textRenderer, text, width / 2, height - 66, 0xFF9CFF8A);
        }
    }

    private static void key(DrawContext context, MinecraftClient client, KeyBinding binding,
                            String label, int x, int y, int width) {
        pill(context, x, y, width, 20, binding.isPressed() ? PRESSED : panelColor());
        context.drawCenteredTextWithShadow(client.textRenderer, label, x + width / 2, y + 6, WHITE);
    }

    public static int crosshairColor() {
        int[] colors = {0xFFB48CFF, 0xFFFFFFFF, 0xFFFF3040, 0xFF40FF60,
                0xFFFFE040, 0xFF40E0FF, 0xFFFFA040, 0xFFFF70C8};
        return colors[Math.floorMod(AuraClient.config.crosshairColor, colors.length)];
    }

    private static int crosshairPaintColor() {
        Config c = AuraClient.config;
        int alpha = Math.max(20, Math.min(100, c.crosshairOpacity)) * 255 / 100;
        return (alpha << 24) | (crosshairColor() & 0x00FFFFFF);
    }

    private static void crosshairRect(DrawContext context, int x1, int y1, int x2, int y2, int color) {
        if (x2 <= x1 || y2 <= y1) return;
        Config c = AuraClient.config;
        if (c.crosshairOutline) {
            int alpha = (color >>> 24) & 255;
            int outline = (alpha << 24) | 0x000000;
            context.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, outline);
        }
        context.fill(x1, y1, x2, y2, color);
    }

    private static float dynamicCrosshairSpread;
    private static long crosshairUpdateNanos;

    public static void crosshair(DrawContext context, int style) {
        MinecraftClient client = MinecraftClient.getInstance();
        float targetSpread = 0.0f;
        boolean entityTarget = false;
        if (AuraClient.config.dynamicCrosshair && client.player != null) {
            double speed = client.player.getVelocity().horizontalLength();
            targetSpread += (float) Math.min(3.5, speed * 8.0);
            if (client.player.isSprinting()) targetSpread += 1.0f;
            if (!client.player.isOnGround()) targetSpread += 0.75f;
            if (client.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult) {
                targetSpread += 1.5f;
                entityTarget = true;
            } else if (client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult) {
                targetSpread += 0.4f;
            }
            if (client.options.attackKey.isPressed()) targetSpread += 0.8f;
        }

        long now = System.nanoTime();
        if (crosshairUpdateNanos == 0L) crosshairUpdateNanos = now;
        float elapsed = Math.max(0.0f, Math.min(0.1f, (now - crosshairUpdateNanos) / 1_000_000_000.0f));
        crosshairUpdateNanos = now;
        float easing = 1.0f - (float) Math.exp(-elapsed * 14.0f);
        dynamicCrosshairSpread += (targetSpread - dynamicCrosshairSpread) * easing;

        drawCrosshairAt(context, context.getScaledWindowWidth() / 2,
                context.getScaledWindowHeight() / 2, style, dynamicCrosshairSpread, entityTarget);
    }

    /** Общий рендер прицела для игрового экрана и предпросмотра редактора. */
    public static void drawCrosshairAt(DrawContext context, int x, int y, int style) {
        drawCrosshairAt(context, x, y, style, 0.0f, false);
    }

    private static void drawCrosshairAt(DrawContext context, int x, int y, int style,
                                        float spread, boolean entityTarget) {
        Config c = AuraClient.config;
        int color = entityTarget && c.dynamicCrosshair ? 0xFFFF7777 : crosshairPaintColor();
        int size = Math.max(3, Math.min(12, c.crosshairSize + Math.round(spread * 0.55f)));
        int thickness = Math.max(1, Math.min(5, c.crosshairThickness));
        int gap = Math.max(0, Math.min(12, c.crosshairGap + Math.round(spread)));

        if (style == 0) {
            if (spread <= 0.05f) {
                // Обычный ванильный прицел, пока динамика не требуется.
                context.fill(x - 5, y, x + 6, y + 1, 0xFFFFFFFF);
                context.fill(x, y - 5, x + 1, y + 6, 0xFFFFFFFF);
            } else {
                int openGap = 2 + Math.round(spread);
                int arm = 4 + Math.round(spread * 0.5f);
                crosshairRect(context, x - openGap - arm, y, x - openGap, y + 1, color);
                crosshairRect(context, x + openGap + 1, y, x + openGap + arm + 1, y + 1, color);
                crosshairRect(context, x, y - openGap - arm, x + 1, y - openGap, color);
                crosshairRect(context, x, y + openGap + 1, x + 1, y + openGap + arm + 1, color);
            }
            return;
        }
        if (style == 1) {
            crosshairRect(context, x - thickness, y - thickness, x + thickness + 1, y + thickness + 1, color);
        } else if (style == 2) {
            crosshairRect(context, x - size - gap, y - thickness / 2, x - gap, y - thickness / 2 + thickness, color);
            crosshairRect(context, x + gap + 1, y - thickness / 2, x + size + gap + 1, y - thickness / 2 + thickness, color);
            crosshairRect(context, x - thickness / 2, y - size - gap, x - thickness / 2 + thickness, y - gap, color);
            crosshairRect(context, x - thickness / 2, y + gap + 1, x - thickness / 2 + thickness, y + size + gap + 1, color);
        } else if (style == 3) {
            int outer = size;
            int inner = Math.max(1, thickness);
            crosshairRect(context, x - outer, y - outer, x + outer + 1, y - outer + inner, color);
            crosshairRect(context, x - outer, y + outer - inner + 1, x + outer + 1, y + outer + 1, color);
            crosshairRect(context, x - outer, y - outer + inner, x - outer + inner, y + outer - inner + 1, color);
            crosshairRect(context, x + outer - inner + 1, y - outer + inner, x + outer + 1, y + outer - inner + 1, color);
        } else if (style == 4) {
            int scale = Math.max(1, size / 6);
            int[] rows = c.crosshairRows == null || c.crosshairRows.length != 15
                    ? Config.defaultCrosshair() : c.crosshairRows;
            for (int row = 0; row < 15; row++) {
                for (int col = 0; col < 15; col++) {
                    if ((rows[row] & (1 << col)) != 0) {
                        int left = x - (15 * scale) / 2 + col * scale;
                        int top = y - (15 * scale) / 2 + row * scale;
                        crosshairRect(context, left, top, left + scale, top + scale, color);
                    }
                }
            }
        } else if (style == 5) {
            int radius = size;
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    double distance = Math.sqrt(dx * dx + dy * dy);
                    if (distance <= radius && distance >= radius - thickness) {
                        crosshairRect(context, x + dx, y + dy, x + dx + 1, y + dy + 1, color);
                    }
                }
            }
        }
    }
}
