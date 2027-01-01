package dev.aura;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;
import org.lwjgl.openal.AL10;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Свои песни .ogg из папки aura_music. Слышно только тебе. */
public final class Music {
    private static final float[] VOLUMES = {0.1f, 0.25f, 0.5f, 0.75f, 1f};
    private static int source;
    private static int buffer;
    private static int track;
    private static boolean playing;
    private static boolean loading;
    private static int request;

    private Music() {
    }

    private static Path folder() {
        Path path = FabricLoader.getInstance().getGameDir().resolve("aura_music");
        try {
            Files.createDirectories(path);
        } catch (Exception e) {
            System.err.println("Aura: не удалось создать папку музыки: " + e);
        }
        return path;
    }

    public static void openFolder() {
        Util.getOperatingSystem().open(folder().toFile());
    }

    private static List<Path> songs() {
        try (Stream<Path> files = Files.list(folder())) {
            return files.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".ogg")).sorted().toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    public static void toggle() {
        if (playing || loading) {
            stop();
        } else {
            play();
        }
    }

    public static void next() {
        stop();
        track++;
        play();
    }

    private static void stop() {
        request++;
        loading = false;
        playing = false;
        if (source != 0 && AL10.alIsSource(source)) {
            AL10.alSourceStop(source);
            AL10.alDeleteSources(source);
        }
        if (buffer != 0 && AL10.alIsBuffer(buffer)) AL10.alDeleteBuffers(buffer);
        source = 0;
        buffer = 0;
        AL10.alGetError();
    }

    private static void play() {
        MinecraftClient client = MinecraftClient.getInstance();
        List<Path> songs = songs();
        if (songs.isEmpty()) {
            Notifications.show(client, "Положи песни .ogg в папку aura_music");
            return;
        }
        Path song = songs.get(Math.floorMod(track, songs.size()));
        int mine = ++request;
        loading = true;
        // длинная песня распаковывается пару секунд, поэтому не в игровом потоке
        Thread thread = new Thread(() -> load(client, song, mine), "Aura music");
        thread.setDaemon(true);
        thread.start();
    }

    private static void load(MinecraftClient client, Path song, int mine) {
        ShortBuffer pcm = null;
        int channels = 0;
        int rate = 0;
        ByteBuffer data = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            byte[] bytes = Files.readAllBytes(song);
            data = MemoryUtil.memAlloc(bytes.length);
            data.put(bytes).flip();
            IntBuffer channelBox = stack.mallocInt(1);
            IntBuffer rateBox = stack.mallocInt(1);
            pcm = STBVorbis.stb_vorbis_decode_memory(data, channelBox, rateBox);
            channels = channelBox.get(0);
            rate = rateBox.get(0);
        } catch (Exception e) {
            System.err.println("Aura: не удалось открыть песню: " + e);
        } finally {
            if (data != null) MemoryUtil.memFree(data);
        }
        ShortBuffer result = pcm;
        int count = channels;
        int speed = rate;
        client.execute(() -> start(client, song, mine, result, count, speed));
    }

    private static void start(MinecraftClient client, Path song, int mine, ShortBuffer pcm, int channels, int rate) {
        try {
            if (mine != request) return;
            loading = false;
            if (pcm == null || channels < 1 || channels > 2) {
                Notifications.show(client, "Эта песня не открылась. Нужен .ogg (Vorbis)");
                return;
            }
            buffer = AL10.alGenBuffers();
            AL10.alBufferData(buffer, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, pcm, rate);
            source = AL10.alGenSources();
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(source, AL10.AL_POSITION, 0f, 0f, 0f);
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0f);
            volume();
            AL10.alSourcePlay(source);
            playing = true;
            String name = song.getFileName().toString();
            Notifications.show(client, "Играет: " + name.substring(0, name.length() - 4));
        } finally {
            if (pcm != null) LibCStdlib.free(pcm);
        }
    }

    private static void volume() {
        AL10.alSourcef(source, AL10.AL_GAIN, VOLUMES[Math.floorMod(AuraClient.config.musicVolume, VOLUMES.length)]);
    }

    public static void tick() {
        if (!playing) return;
        if (!AL10.alIsSource(source)) {
            // игра перезапустила звук, например сменили наушники
            source = 0;
            buffer = 0;
            playing = false;
            return;
        }
        volume();
        if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED) next();
    }
}
