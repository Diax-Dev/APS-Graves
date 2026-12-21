package diax.apsgraves.registry;

import diax.apsgraves.APS_Graves;
import diax.apsgraves.block.GraveBlock;
import diax.apsgraves.block.GraveBlockEntity;
import diax.apsgraves.block.GraveShellBlock;
import diax.apsgraves.item.DeathCoinItem;
import diax.apsgraves.item.GraveCompassItem;
import diax.apsgraves.screen.GraveScreenHandler;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

public final class ModContent {
    public static final Block GRAVE_BLOCK = Registry.register(
            Registries.BLOCK,
            Identifier.of(APS_Graves.MOD_ID, "grave"),
            new GraveBlock(GraveBlock.createSettings())
    );

    public static final Block SHELL_BLOCK = Registry.register(
            Registries.BLOCK,
            Identifier.of(APS_Graves.MOD_ID, "grave_shell"),
            new GraveShellBlock(AbstractBlock.Settings.create().nonOpaque().noCollision().dropsNothing())
    );

    public static final Item GRAVE_ITEM = Registry.register(
            Registries.ITEM,
            Identifier.of(APS_Graves.MOD_ID, "grave"),
            new BlockItem(GRAVE_BLOCK, new Item.Settings())
    );

    public static final Item DEATH_COIN = Registry.register(
            Registries.ITEM,
            Identifier.of(APS_Graves.MOD_ID, "death_coin"),
            new DeathCoinItem(new Item.Settings().maxCount(16))
    );

    public static final Item GRAVE_COMPASS = Registry.register(
            Registries.ITEM,
            Identifier.of(APS_Graves.MOD_ID, "grave_compass"),
            new GraveCompassItem(new Item.Settings().maxCount(1))
    );

    public static final BlockEntityType<GraveBlockEntity> GRAVE_BLOCK_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE,
            Identifier.of(APS_Graves.MOD_ID, "grave"),
            FabricBlockEntityTypeBuilder.create(GraveBlockEntity::new, GRAVE_BLOCK).build()
    );

    public static final ScreenHandlerType<GraveScreenHandler> GRAVE_SCREEN_HANDLER = Registry.register(
            Registries.SCREEN_HANDLER,
            Identifier.of(APS_Graves.MOD_ID, "grave"),
            new ScreenHandlerType<>(GraveScreenHandler::new, FeatureFlags.VANILLA_FEATURES)
    );

    private ModContent() {
    }

    public static void init() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> {
            entries.add(DEATH_COIN);
            entries.add(GRAVE_COMPASS);
        });
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL).register(entries -> entries.add(GRAVE_ITEM));
    }
}
