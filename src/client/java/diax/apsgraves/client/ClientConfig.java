package diax.apsgraves.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

@Environment(EnvType.CLIENT)
public class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    public int version = 2;
    public boolean renderCrushedPlayer = true;
    public float playerScale = 1.11f;
    public float thickness = 0.3f;
    public float bodyHeight = 0.05f;
    public float poseVariation = 1.0f;
    public int maxRenderDistance = 48;
    public boolean shellDiagonal = true;
    public float shellYawDegrees = 45.0f;
    public float shellTiltDegrees = 20.0f;
    public float shellPivotHeight = 0.26f;
    public float shellScale = 1.0f;
    public float shellYOffset = 0.0f;
    public int shellRenderDistance = 128;
    public boolean meteorAnimation = true;
    public float meteorHeight = 24.0f;
    public float meteorSlide = 10.0f;
    public boolean showGraveInfoPanel = true;

    public static ClientConfig get() {
        return instance;
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("apsgraves_client.json");
        ClientConfig loaded = null;
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                loaded = GSON.fromJson(reader, ClientConfig.class);
            } catch (Exception ignored) {
            }
        }
        instance = loaded == null ? new ClientConfig() : loaded;
        if (instance.version < 2) {
            instance.version = 2;
            instance.playerScale = 1.11f;
        }
        instance.playerScale = Math.max(0.1f, Math.min(2.0f, instance.playerScale));
        instance.thickness = Math.max(0.05f, Math.min(1.0f, instance.thickness));
        instance.maxRenderDistance = Math.max(8, instance.maxRenderDistance);
        instance.shellScale = Math.max(0.25f, Math.min(6.0f, instance.shellScale));
        instance.shellRenderDistance = Math.max(16, instance.shellRenderDistance);
        save();
    }

    public static void save() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("apsgraves_client.json");
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(instance, writer);
            }
        } catch (Exception ignored) {
        }
    }
}
