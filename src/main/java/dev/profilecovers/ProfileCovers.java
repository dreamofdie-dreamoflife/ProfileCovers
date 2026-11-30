package dev.profilecovers;

import com.google.gson.Gson;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ProfileCovers implements ClientModInitializer {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("profilecovers").resolve("config.json");
    private static final Gson JSON = new Gson();
    private record Settings(String selected) {}
    public static volatile String selected = "";
    private static KeyBinding openKey;

    static boolean isGalleryKey(int key, int scanCode) {
        return openKey != null && openKey.matchesKey(key, scanCode);
    }

    @Override
    public void onInitializeClient() {
        try {
            if (Files.isRegularFile(CONFIG)) {
                Settings settings = JSON.fromJson(Files.readString(CONFIG), Settings.class);
                if (settings != null && settings.selected() != null) selected = settings.selected();
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("ProfileCovers").warn("Unable to read selection", e);
        }

        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.profilecovers.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8,
                "key.categories.profilecovers"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new CoversScreen());
            }
        });
        Catalog.refresh();
    }

    static void select(String id) {
        selected = id;
        try {
            Files.createDirectories(CONFIG.getParent());
            Files.writeString(CONFIG, JSON.toJson(new Settings(id)));
        } catch (IOException e) {
            LoggerFactory.getLogger("ProfileCovers").warn("Unable to save selection", e);
        }
    }
}
