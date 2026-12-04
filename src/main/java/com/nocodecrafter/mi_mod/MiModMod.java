package com.nocodecrafter.mi_mod;

import com.nocodecrafter.mi_mod.command.DifficultyCommand;
import com.nocodecrafter.mi_mod.config.ConfigManager;
import com.nocodecrafter.mi_mod.entity.DragonCrabEntity;
import com.nocodecrafter.mi_mod.dungeon.DungeonGateBlock;
import com.nocodecrafter.mi_mod.dungeon.MeteoriteBlock;
import com.nocodecrafter.mi_mod.dungeon.DungeonManager;
import com.nocodecrafter.mi_mod.dungeon.DungeonMineMobManager;
import com.nocodecrafter.mi_mod.dungeon.MineOreMarkerBlock;
import com.nocodecrafter.mi_mod.dungeon.DungeonCommand;
import com.nocodecrafter.mi_mod.dungeon.DungeonSigilItem;
import com.nocodecrafter.mi_mod.items.LifeCrystalItem;
import com.nocodecrafter.mi_mod.items.ResurrectionCrystalItem;
import net.minecraft.world.level.block.state.BlockBehaviour;
import com.nocodecrafter.mi_mod.entity.DragonCrabManager;
import com.nocodecrafter.mi_mod.mechanics.MobMechanics;
import com.nocodecrafter.mi_mod.mechanics.MobLootManager;
import com.nocodecrafter.mi_mod.mechanics.PlayerMechanics;
import com.nocodecrafter.mi_mod.mechanics.SpecialCreatureManager;
import com.nocodecrafter.mi_mod.mechanics.SpawnControlManager;
import com.nocodecrafter.mi_mod.network.StageEditorPayload;
import com.nocodecrafter.mi_mod.network.MobSelectorPayload;
import com.nocodecrafter.mi_mod.network.ResurrectionMenuPayload;
import com.nocodecrafter.mi_mod.network.ResurrectPlayerPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import com.nocodecrafter.mi_mod.permadeath.PermadeathManager;
import com.nocodecrafter.mi_mod.progression.ProgressionManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.SpawnEggItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MiModMod implements ModInitializer {
    public static final String MOD_ID = "mi_mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final EntityType<DragonCrabEntity> DRAGON_CRAB = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, id("dragon_crab"),
            FabricEntityType.Builder.createMob(DragonCrabEntity::new, MobCategory.MONSTER,
                    builder -> builder.spawnRestriction(SpawnPlacementTypes.IN_WATER,
                            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DragonCrabEntity::canSpawn))
                    .sized(2.2F, 1.2F).clientTrackingRange(8).build());
    public static final Item DRAGON_CRAB_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM, id("dragon_crab_spawn_egg"),
            new SpawnEggItem(DRAGON_CRAB, 0x1B4664, 0xC75F4E, new Item.Properties()));
    /** Creative-only, unbreakable Mirror template markers; no recipes or natural generation. */
    public static final Block MX_MARKER = Registry.register(BuiltInRegistries.BLOCK, id("mx"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).noLootTable()));
    public static final Item MX_MARKER_ITEM = Registry.register(BuiltInRegistries.ITEM, id("mx"),
            new BlockItem(MX_MARKER, new Item.Properties()));
    public static final Block MN_MARKER = Registry.register(BuiltInRegistries.BLOCK, id("mn"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).noLootTable()));
    public static final Item MN_MARKER_ITEM = Registry.register(BuiltInRegistries.ITEM, id("mn"),
            new BlockItem(MN_MARKER, new Item.Properties()));

    public static final Block DUNGEON_FRAME = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_frame"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).requiresCorrectToolForDrops()));
    public static final Block DUNGEON_FRAME_CAP = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_frame_cap"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).requiresCorrectToolForDrops()));
    public static final Block DUNGEON_FRAME_GOLD = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_frame_gold"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).requiresCorrectToolForDrops()));
    public static final Block DUNGEON_FRAME_ANDESITE = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_frame_andesite"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).requiresCorrectToolForDrops()));
    public static final Block DUNGEON_FRAME_COPPER = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_frame_copper"),
            new Block(BlockBehaviour.Properties.of().strength(-1.0F).requiresCorrectToolForDrops()));
    public static final Block METEORITE_BLOCK = Registry.register(BuiltInRegistries.BLOCK, id("meteorite_block"),
            new MeteoriteBlock(BlockBehaviour.Properties.of().strength(3.0F, 6.0F).requiresCorrectToolForDrops()));
    public static final Item METEORITE_BLOCK_ITEM = Registry.register(BuiltInRegistries.ITEM, id("meteorite_block"),
            new BlockItem(METEORITE_BLOCK, new Item.Properties()));
    public static final DungeonGateBlock DUNGEON_GATE = Registry.register(BuiltInRegistries.BLOCK, id("dungeon_gate"),
            new DungeonGateBlock(BlockBehaviour.Properties.of().strength(-1.0F).noCollission().noOcclusion().lightLevel(state -> 12)));
    /** Creative-only marker used in mirror mine templates; converted when rooms are copied. */
    public static final Block MINE_ORE_MARKER = Registry.register(BuiltInRegistries.BLOCK, id("mine_ore_marker"),
            new MineOreMarkerBlock(BlockBehaviour.Properties.of().strength(3.0F).requiresCorrectToolForDrops()));
    public static final Item MINE_ORE_MARKER_ITEM = Registry.register(BuiltInRegistries.ITEM, id("mine_ore_marker"),
            new BlockItem(MINE_ORE_MARKER, new Item.Properties()));
    public static final Item DUNGEON_SIGIL = Registry.register(BuiltInRegistries.ITEM, id("dungeon_sigil"),
            new DungeonSigilItem(new Item.Properties().stacksTo(16)));
    public static final Item CRAB_SHELL = Registry.register(
            BuiltInRegistries.ITEM, id("crab_shell"), new Item(new Item.Properties()));
    /** Uncraftable consumable: grants one life to a living player, up to the configured cap. */
    public static final Item LIFE_CRYSTAL = Registry.register(
            BuiltInRegistries.ITEM, id("life_crystal"),
            new LifeCrystalItem(new Item.Properties().stacksTo(16)));
    /** Uncraftable consumable: opens a selector and revives one eliminated online player with one life. */
    public static final Item RESURRECTION_CRYSTAL = Registry.register(
            BuiltInRegistries.ITEM, id("resurrection_crystal"),
            new ResurrectionCrystalItem(new Item.Properties().stacksTo(16)));

    /**
     * Dedicated creative inventory page for every player-facing item from Mi Mod.
     * Add future registered items here so they remain grouped in one place.
     */
    public static final CreativeModeTab MI_MOD_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB, id("main"),
            FabricItemGroup.builder()
                    .title(Component.translatable("itemGroup.mi_mod"))
                    .icon(() -> new ItemStack(LIFE_CRYSTAL))
                    .displayItems((parameters, output) -> {
                        output.accept(DRAGON_CRAB_SPAWN_EGG);
                        output.accept(DUNGEON_SIGIL);
                        output.accept(CRAB_SHELL);
                        output.accept(LIFE_CRYSTAL);
                        output.accept(RESURRECTION_CRYSTAL);
                        output.accept(METEORITE_BLOCK_ITEM);
                        output.accept(MINE_ORE_MARKER_ITEM);
                        output.accept(MX_MARKER_ITEM);
                        output.accept(MN_MARKER_ITEM);
                    })
                    .build());

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(StageEditorPayload.TYPE, StageEditorPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(MobSelectorPayload.TYPE, MobSelectorPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ResurrectionMenuPayload.TYPE, ResurrectionMenuPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ResurrectPlayerPayload.TYPE, ResurrectPlayerPayload.STREAM_CODEC);
        ConfigManager.loadGlobal();
        SpawnControlManager.init();
        DragonCrabManager.init();
        DungeonManager.init();
        DungeonMineMobManager.init();
        ProgressionManager.init();
        MobMechanics.init();
        MobLootManager.init();
        SpecialCreatureManager.init();
        PlayerMechanics.init();
        PermadeathManager.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> { DifficultyCommand.register(dispatcher); DungeonCommand.register(dispatcher); });
        LOGGER.info("[mi_mod] loaded {} difficulty levels, permadeath {}, dragon_crab registered",
                ConfigManager.levels().size(), ConfigManager.general().permadeath.enabled ? "ON" : "OFF");
    }
}
