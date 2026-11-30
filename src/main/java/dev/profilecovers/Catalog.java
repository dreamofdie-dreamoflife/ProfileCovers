package dev.profilecovers;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Catalog {
    private static final String BASE = "https://raw.githubusercontent.com/dreamofdie-dreamoflife/ProfileCovers/main/";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final ExecutorService DOWNLOADS = Executors.newFixedThreadPool(5, job -> {
        Thread thread = new Thread(job, "Profile Covers");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, CompletableFuture<byte[]>> IMAGES = new ConcurrentHashMap<>();
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Gson JSON = new Gson();
    static volatile List<Cover> covers = List.of();
    static volatile boolean loading;
    static volatile boolean failed;

    private Catalog() {}

    public record Cover(String id, List<String> frames, int frameMillis) {
        public String frame(long millis) {
            return frames.get((int) (millis / frameMillis % frames.size()));
        }
    }

    static void refresh() {
        if (loading) return;
        loading = true;
        failed = false;
        CompletableFuture.supplyAsync(() -> {
            Cover[] entries = JSON.fromJson(new String(fetch("catalog.json", 250_000),
                    java.nio.charset.StandardCharsets.UTF_8), Cover[].class);
            return Arrays.stream(entries).filter(cover -> cover.id != null && cover.frames != null
                    && !cover.frames.isEmpty() && cover.frames.size() <= 128 && cover.frameMillis >= 20
                    && cover.frames.stream().allMatch(name -> name.matches("[a-f0-9]{24}\\.png"))).toList();
        }, DOWNLOADS).whenComplete((entries, error) -> {
            if (error == null) {
                covers = entries;
                Cover selected = active();
                if (selected != null) preload(selected);
            } else {
                failed = true;
            }
            loading = false;
        });
    }

    public static Cover active() {
        for (Cover cover : covers) {
            if (cover.id.equals(ProfileCovers.selected)) return cover;
        }
        return null;
    }

    static void preload(Cover cover) {
        cover.frames.forEach(Catalog::request);
    }

    private static CompletableFuture<byte[]> request(String name) {
        return IMAGES.computeIfAbsent(name, key ->
                CompletableFuture.supplyAsync(() -> fetch("covers/" + key, 512_000), DOWNLOADS));
    }

    public static byte[] pixels(String name) {
        return request(name).getNow(null);
    }

    static void retry() {
        IMAGES.entrySet().removeIf(entry -> entry.getValue().isCompletedExceptionally());
        refresh();
    }

    static Identifier texture(String name) {
        Identifier existing = TEXTURES.get(name);
        if (existing != null) return existing;
        try {
            byte[] data = pixels(name);
            if (data == null) return null;
            NativeImage image = NativeImage.read(data);
            if (image.getWidth() != 256 || image.getHeight() != 256) {
                image.close();
                return null;
            }
            for (int y = 0; y < 90; y++) {
                for (int x = 0; x < 176; x++) {
                    int argb = image.getColorArgb(x, y);
                    int gray = (54 * (argb >> 16 & 255) + 183 * (argb >> 8 & 255) + 19 * (argb & 255)) >> 8;
                    image.setColorArgb(x, y, (argb & 0xff000000) | (gray * 0x010101));
                }
            }
            Identifier id = Identifier.of("profilecovers", "remote/" + name);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(image));
            TEXTURES.put(name, id);
            return id;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static byte[] fetch(String path, int limit) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
                    .timeout(Duration.ofSeconds(15)).build();
            HttpResponse<java.io.InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                byte[] bytes = body.readNBytes(limit + 1);
                if (bytes.length > limit) throw new IOException("Asset exceeds size limit");
                return bytes;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
