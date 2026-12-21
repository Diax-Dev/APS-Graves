package diax.apsgraves.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import diax.apsgraves.block.GraveColor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.World;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GraveConfig {
    public enum ColorMode { RANDOM, PER_PLAYER, SEQUENTIAL, FIXED }

    public enum ExpireAction { DROP, DELETE }

    public enum CoinOrder { LATEST, OLDEST, NEAREST }
    public enum MapLink { NONE, XAERO, JOURNEYMAP, BOTH }

    public enum DuplicateAction { DELETE, KEEP }

    public enum AutoEquip { EMPTY_ONLY, SWAP_IF_BETTER, ALWAYS }

    public static class DimensionRule {
        public Boolean enabled;
        public Integer expireAfterSeconds;
        public Integer publicAfterSeconds;
        public Boolean storeExperience;
        public Integer experiencePercent;
        public Integer placementSearchRadius;
    }

    public record Rules(boolean enabled, int expireAfterSeconds, int publicAfterSeconds, boolean storeExperience, int experiencePercent, int placementSearchRadius) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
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
    public boolean storeTrinkets = true;
    public AutoEquip autoEquip = AutoEquip.ALWAYS;
    public boolean autoEquipAccessories = true;

    public boolean storeExperience = true;
    public int experiencePercent = 100;
    public boolean autoClaimExperienceOnClose = true;

    public boolean opsCanOpen = true;
    public int opPermissionLevel = 2;
    public int publicAfterSeconds = -1;
    public boolean sneakQuickClaim = true;
    public boolean bypassClaimProtection = true;
    public boolean bypassClaimForNonOwners = false;

    public boolean snapshotsEnabled = true;
    public int snapshotRetentionDays = 14;
    public boolean trackStats = true;
    public boolean playerStatsCommand = true;

    public boolean integrityCheck = true;
    public boolean adoptUnknownGraves = true;
    public DuplicateAction duplicateAction = DuplicateAction.DELETE;
    public boolean overflowToLinkedGraves = true;
    public boolean mergeNearbyGraves = false;
    public int mergeRadius = 8;
    public boolean mergeRefreshTimer = true;
    public int orphanScanLimit = 500;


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
    public boolean explosionProof = true;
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

    public int adminPermissionLevel = 2;
    public boolean adminBroadcast = true;
    public Map<String, DimensionRule> dimensionRules = defaultRules();

    public boolean coinOpensLog = true;
    public boolean deathLogCommand = true;
    public boolean collectionTracker = true;
    public boolean previewSummary = true;
    public boolean previewShowsContents = true;
    public boolean allowGraveNotes = true;
    public int maxNotesPerGrave = 5;
    public int maxNoteLength = 60;
    public boolean allowCustomEpitaphs = true;
    public int maxEpitaphLength = 48;
    public MapLink mapLinkMode = MapLink.XAERO;
    public boolean copyCoordsLink = true;
    public boolean whereCommand = true;
    public boolean giveCompassOnRespawn = false;
    public int compassIntervalTicks = 10;
    public boolean compassShowDistance = true;
    public boolean compassCrossDimension = true;
    public boolean cobblemonWakeUp = false;
    public int wakeUpChancePercent = 3;
    public int wakeUpShinyChancePercent = 15;
    public int wakeUpLevel = 15;
    public boolean wakeUpOwnerOnly = true;
    public String wakeUpCommand = "spawnpokemonat {x} {y} {z} minior level={level} {shiny}";
    public boolean advancements = true;
    public int brinkSeconds = 60;
    public int meteorDelayTicks = 24;
    public boolean impactEffects = true;
    public int impactParticleCount = 30;
    public int shinyChimeChancePercent = 3;
    public Map<String, String> colorParticles = defaultParticles();
    public Map<String, Float> colorPitch = defaultPitch();
    public Map<String, String> colorSounds = new LinkedHashMap<>();
    public boolean playerListCommand = true;
    public boolean playerListShowsCoordinates = true;

    private static Map<String, String> defaultParticles() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("red", "minecraft:flame");
        map.put("orange", "minecraft:lava");
        map.put("yellow", "minecraft:electric_spark");
        map.put("green", "minecraft:happy_villager");
        map.put("blue", "minecraft:snowflake");
        map.put("indigo", "minecraft:enchant");
        map.put("violet", "minecraft:portal");
        map.put("shiny", "minecraft:end_rod");
        return map;
    }

    private static Map<String, Float> defaultPitch() {
        Map<String, Float> map = new LinkedHashMap<>();
        map.put("red", 0.7F);
        map.put("orange", 0.8F);
        map.put("yellow", 0.9F);
        map.put("green", 1.0F);
        map.put("blue", 1.1F);
        map.put("indigo", 1.2F);
        map.put("violet", 1.35F);
        map.put("shiny", 1.6F);
        return map;
    }

    private static Map<String, DimensionRule> defaultRules() {
        Map<String, DimensionRule> rules = new LinkedHashMap<>();
        rules.put("minecraft:overworld", new DimensionRule());
        rules.put("minecraft:the_nether", new DimensionRule());
        rules.put("minecraft:the_end", new DimensionRule());
        return rules;
    }

    public Rules rules(RegistryKey<World> dimension) {
        DimensionRule rule = dimension == null ? null : dimensionRules.get(dimension.getValue().toString());
        if (rule == null) {
            return new Rules(enabled, expireAfterSeconds, publicAfterSeconds, storeExperience, experiencePercent, placementSearchRadius);
        }
        return new Rules(
                rule.enabled != null ? rule.enabled && enabled : enabled,
                rule.expireAfterSeconds != null ? Math.max(0, rule.expireAfterSeconds) : expireAfterSeconds,
                rule.publicAfterSeconds != null ? rule.publicAfterSeconds : publicAfterSeconds,
                rule.storeExperience != null ? rule.storeExperience : storeExperience,
                rule.experiencePercent != null ? Math.max(0, Math.min(100, rule.experiencePercent)) : experiencePercent,
                rule.placementSearchRadius != null ? Math.max(0, Math.min(16, rule.placementSearchRadius)) : placementSearchRadius
        );
    }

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
        if (duplicateAction == null) duplicateAction = DuplicateAction.DELETE;
        if (autoEquip == null) autoEquip = AutoEquip.ALWAYS;
        if (mapLinkMode == null) mapLinkMode = MapLink.XAERO;
        if (colorParticles == null) colorParticles = defaultParticles();
        if (colorPitch == null) colorPitch = defaultPitch();
        if (colorSounds == null) colorSounds = new LinkedHashMap<>();
        if (wakeUpCommand == null || wakeUpCommand.isBlank()) wakeUpCommand = "spawnpokemonat {x} {y} {z} minior level={level} {shiny}";
        wakeUpChancePercent = Math.max(0, Math.min(100, wakeUpChancePercent));
        wakeUpShinyChancePercent = Math.max(0, Math.min(100, wakeUpShinyChancePercent));
        wakeUpLevel = Math.max(1, Math.min(100, wakeUpLevel));
        brinkSeconds = Math.max(1, brinkSeconds);
        meteorDelayTicks = Math.max(0, Math.min(100, meteorDelayTicks));
        impactParticleCount = Math.max(0, Math.min(200, impactParticleCount));
        shinyChimeChancePercent = Math.max(0, Math.min(100, shinyChimeChancePercent));
        compassIntervalTicks = Math.max(1, Math.min(100, compassIntervalTicks));
        mergeRadius = Math.max(1, Math.min(64, mergeRadius));
        maxNotesPerGrave = Math.max(1, Math.min(20, maxNotesPerGrave));
        maxNoteLength = Math.max(8, Math.min(200, maxNoteLength));
        maxEpitaphLength = Math.max(8, Math.min(120, maxEpitaphLength));
        snapshotRetentionDays = Math.max(0, snapshotRetentionDays);
        orphanScanLimit = Math.max(1, orphanScanLimit);
        if (enabledColors == null) enabledColors = new ArrayList<>();
        if (dimensionRules == null) dimensionRules = defaultRules();
        dimensionRules.values().removeIf(rule -> rule == null);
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
        adminPermissionLevel = Math.max(0, Math.min(4, adminPermissionLevel));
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
