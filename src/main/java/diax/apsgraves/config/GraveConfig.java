package diax.apsgraves.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import diax.apsgraves.block.GraveColor;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GraveConfig {
    public enum ColorMode { RANDOM, PER_PLAYER, SEQUENTIAL, FIXED }

    public enum ExpireAction { DROP, DELETE }

    public enum CoinOrder { LATEST, OLDEST, NEAREST }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static GraveConfig instance = new GraveConfig();

    public boolean enabled = true;
    public boolean respectKeepInventory = true;
    public boolean respectVanishingCurse = true;
    public boolean createGraveInCreative = true;
    public boolean createGraveInSpectator = false;
    public boolean createEmptyGraves = false;
    public int placementSearchRadius = 4;
    public boolean voidRescue = true;
    public boolean restoreToOriginalSlots = true;
    public boolean storeAccessories = true;

    public boolean storeExperience = true;
    public int experiencePercent = 100;
    public boolean autoClaimExperienceOnClose = true;

    public boolean opsCanOpen = true;
    public int opPermissionLevel = 2;
    public int publicAfterSeconds = -1;
    public boolean sneakQuickClaim = true;

    public int expireAfterSeconds = 0;
    public ExpireAction expireAction = ExpireAction.DROP;
    public int maxGravesPerPlayer = 0;
    public ExpireAction overflowAction = ExpireAction.DROP;

    public ColorMode colorMode = ColorMode.RANDOM;
    public String fixedColor = "red";
    public int shinyChancePercent = 5;
    public boolean avoidRepeatingColor = true;
    public List<String> enabledColors = new ArrayList<>(Arrays.asList("red", "orange", "yellow", "green", "blue", "indigo", "violet", "shiny"));

    public boolean breakable = false;
    public float hardness = 3.5f;
    public float blastResistance = 3600000.0f;
    public int lightLevel = 6;

    public boolean ambientParticles = true;
    public int particleIntervalTicks = 10;
    public boolean playSounds = true;
    public boolean announceCoordinates = true;
    public boolean announceDimension = true;

    public boolean coinRemoteClaim = true;
    public boolean coinConsumed = true;
    public boolean coinRequiredForCommand = true;
    public boolean coinCrossDimension = true;
    public int coinMaxDistance = 0;
    public CoinOrder coinOrder = CoinOrder.LATEST;

    public boolean playerListCommand = true;
    public boolean playerListShowsCoordinates = true;

    public static GraveConfig get() {
        return instance;
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("apsgraves.json");
    }

    public static void load() {
        Path path = path();
        GraveConfig loaded = null;
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                loaded = GSON.fromJson(reader, GraveConfig.class);
            } catch (Exception ignored) {
            }
        }
        instance = loaded == null ? new GraveConfig() : loaded;
        instance.sanitize();
        save();
    }

    public static void save() {
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(instance, writer);
            }
        } catch (IOException ignored) {
        }
    }

    private void sanitize() {
        if (expireAction == null) expireAction = ExpireAction.DROP;
        if (overflowAction == null) overflowAction = ExpireAction.DROP;
        if (colorMode == null) colorMode = ColorMode.RANDOM;
        if (coinOrder == null) coinOrder = CoinOrder.LATEST;
        if (enabledColors == null) enabledColors = new ArrayList<>();
        if (fixedColor == null) fixedColor = "red";
        placementSearchRadius = Math.max(0, Math.min(16, placementSearchRadius));
        experiencePercent = Math.max(0, Math.min(100, experiencePercent));
        shinyChancePercent = Math.max(0, Math.min(100, shinyChancePercent));
        lightLevel = Math.max(0, Math.min(15, lightLevel));
        particleIntervalTicks = Math.max(1, particleIntervalTicks);
        maxGravesPerPlayer = Math.max(0, maxGravesPerPlayer);
        expireAfterSeconds = Math.max(0, expireAfterSeconds);
        coinMaxDistance = Math.max(0, coinMaxDistance);
        opPermissionLevel = Math.max(0, Math.min(4, opPermissionLevel));
    }

    public List<GraveColor> colorPool() {
        List<GraveColor> pool = new ArrayList<>();
        for (String name : enabledColors) {
            GraveColor color = GraveColor.byName(name);
            if (color != null && !pool.contains(color)) pool.add(color);
        }
        if (pool.isEmpty()) pool.addAll(Arrays.asList(GraveColor.values()));
        return pool;
    }

    public GraveColor fixedColorValue() {
        GraveColor color = GraveColor.byName(fixedColor);
        return color == null ? GraveColor.RED : color;
    }
}
