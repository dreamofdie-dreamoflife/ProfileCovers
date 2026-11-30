package dev.profilecovers;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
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
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipInputStream;

public final class Catalog {
    static final int TEXTURE_WIDTH = 704;
    static final int TEXTURE_HEIGHT = 360;
    private static final String BASE = "https://raw.githubusercontent.com/dreamofdie-dreamoflife/ProfileCovers/main/";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final ExecutorService DOWNLOADS = downloadPool(4);
    private static final ExecutorService PREFETCH = downloadPool(2);
    private static final Map<String, CompletableFuture<byte[]>> IMAGES = new ConcurrentHashMap<>();
    private static final Map<String, CompletableFuture<Map<String, byte[]>>> ANIMATIONS = new ConcurrentHashMap<>();
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Gson JSON = new Gson();
    static volatile List<Cover> covers = List.of();
    static volatile boolean loading;
    static volatile boolean failed;

    private Catalog() {}

    private static ExecutorService downloadPool(int threads) {
        return Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, "Profile Covers");
            thread.setDaemon(true);
            return thread;
        });
    }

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
            return Arrays.stream(entries).filter(cover -> cover.id != null && cover.id.matches("[a-z0-9-]{1,64}") && cover.frames != null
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
        request(cover.frames.getFirst());
        if (cover.frames.size() > 1) animation(cover);
    }

    private static CompletableFuture<byte[]> request(String name) {
        return IMAGES.computeIfAbsent(name, key -> CompletableFuture
                .supplyAsync(() -> fetch("covers-restored/" + key, 1_000_000), DOWNLOADS));
    }

    private static CompletableFuture<Map<String, byte[]>> animation(Cover cover) {
        return ANIMATIONS.computeIfAbsent(cover.id, key -> {
            CompletableFuture<Map<String, byte[]>> pending = CompletableFuture
                    .supplyAsync(() -> readAnimation(cover), PREFETCH);
            pending.whenComplete((frames, error) -> {
                if (error != null) CompletableFuture.delayedExecutor(4, TimeUnit.SECONDS)
                        .execute(() -> ANIMATIONS.remove(key, pending));
            });
            return pending;
        });
    }

    private static Map<String, byte[]> readAnimation(Cover cover) {
        byte[] zip = fetch("animations/" + cover.id + ".zip", 32_000_000);
        Map<String, byte[]> frames = new HashMap<>();
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var entry = input.getNextEntry(); entry != null; entry = input.getNextEntry()) {
                String name = entry.getName();
                if (!cover.frames.contains(name) || frames.containsKey(name)) {
                    throw new IOException("Unexpected animation frame: " + name);
                }
                byte[] data = input.readNBytes(1_000_001);
                if (data.length > 1_000_000) throw new IOException("Animation frame exceeds limit");
                frames.put(name, data);
            }
            if (frames.size() != cover.frames.size()) throw new IOException("Incomplete animation");
            return frames;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static void retry() {
        IMAGES.entrySet().removeIf(entry -> entry.getValue().isCompletedExceptionally());
        ANIMATIONS.entrySet().removeIf(entry -> entry.getValue().isCompletedExceptionally());
        refresh();
    }

    public static Identifier texture(Cover cover, long millis) {
        String first = cover.frames.getFirst();
        if (cover.frames.size() > 1) {
            var pending = animation(cover);
            if (pending.isDone() && !pending.isCompletedExceptionally()) {
                Map<String, byte[]> frames = pending.getNow(null);
                if (frames != null) {
                    String name = cover.frame(millis);
                    Identifier id = texture(name, frames.get(name));
                    if (id != null) return id;
                }
            }
        }
        var pending = request(first);
        return texture(first, pending.isDone() && !pending.isCompletedExceptionally() ? pending.getNow(null) : null);
    }

    private static Identifier texture(String name, byte[] data) {
        Identifier existing = TEXTURES.get(name);
        if (existing != null || data == null) return existing;
        try {
            NativeImage image = NativeImage.read(data);
            if (image.getWidth() != TEXTURE_WIDTH || image.getHeight() != TEXTURE_HEIGHT) {
                image.close();
                return null;
            }
            Identifier id = Identifier.of("profilecovers", "remote/" + name);
            var texture = new NativeImageBackedTexture(image);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
            texture.setFilter(true, false);
            TEXTURES.put(name, id);
            return id;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static byte[] fetch(String path, int limit) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
                    .timeout(Duration.ofSeconds(25)).build();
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
