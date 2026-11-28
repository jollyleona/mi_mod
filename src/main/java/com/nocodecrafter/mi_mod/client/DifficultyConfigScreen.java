package com.nocodecrafter.mi_mod.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.nocodecrafter.mi_mod.config.LevelConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Server-backed difficulty editor. Mob selection and help stay entirely inside this screen. */
public final class DifficultyConfigScreen extends Screen {
    private final List<LevelConfig> levels = new ArrayList<>();
    private final List<ResourceLocation> availableMobs = new ArrayList<>();
    private final Set<String> selectedMobIds = new LinkedHashSet<>();
    private final List<Button> mobChoiceButtons = new ArrayList<>();
    private final List<String> blockedSpawnIds = new ArrayList<>();
    private int selectedLevel;
    private int tab;
    private int mobPage;
    private boolean allMobs = true;
    private boolean showMobHelp;
    private boolean showSpecialHelp;
    private String mobFilter = "";
    private String mobHealthValue = "1.0", mobDamageValue = "1.0", mobSpeedValue = "1.0";
    private String blockedValue = "", unlockedValue = "";
    private boolean mobFieldsInitialized;

    private EditBox name, description, day, color, health, damage, speed, extra;
    private EditBox playerHealth, regeneration, difficulty, mechanics, creatures, events;
    private EditBox mobSearch, mobHealth, mobDamage, mobSpeed, blockedSpawns, unlockedSpecials;
    private EditBox specialId, specialName, specialBases, specialWeight, specialHealth, specialDamage, specialSpeed, specialAbility;

    public DifficultyConfigScreen(int selectedIndex, String levelsJson, String blockedSpawnsJson) {
        super(Component.literal("mi_mod · Editor de dificultad"));
        try {
            JsonArray array = JsonParser.parseString(levelsJson).getAsJsonArray();
            for (var element : array) {
                LevelConfig level = new Gson().fromJson(element, LevelConfig.class);
                if (level != null) levels.add(level);
            }
        } catch (Exception ignored) {}
        try {
            var blocked = JsonParser.parseString(blockedSpawnsJson).getAsJsonArray();
            for (var element : blocked) if (element.isJsonPrimitive()) blockedSpawnIds.add(element.getAsString());
        } catch (Exception ignored) {}
        selectedLevel = Math.max(0, Math.min(selectedIndex, Math.max(0, levels.size() - 1)));
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
            if (type != null && type.getCategory() != MobCategory.MISC) availableMobs.add(id);
        }
        availableMobs.sort(Comparator.comparing(id -> BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString().toLowerCase()));
    }

    @Override
    protected void init() {
        clearWidgets();
        mobChoiceButtons.clear();
        if (levels.isEmpty()) {
            addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                    .bounds(width / 2 - 40, height - 32, 80, 20).build());
            return;
        }

        int tabWidth = Math.min(130, (width - 130) / 3);
        int start = width / 2 - (tabWidth * 3 + 8) / 2;
        addRenderableWidget(Button.builder(Component.literal("Etapa"), b -> switchTab(0))
                .bounds(start, 8, tabWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Mobs y apariciones"), b -> switchTab(1))
                .bounds(start + tabWidth + 4, 8, tabWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Criaturas especiales"), b -> switchTab(2))
                .bounds(start + (tabWidth + 4) * 2, 8, tabWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                .bounds(width - 62, 36, 55, 20).build());

        if (tab == 0) initStageTab();
        else if (tab == 1) initMobsTab();
        else initSpecialTab();
    }

    private void switchTab(int next) {
        rememberMobFields();
        if (tab == 0) saveStage();
        tab = next;
        init();
    }

    private void initStageTab() {
        int x = width / 2 - 190, y = 105;
        LevelConfig l = levels.get(selectedLevel);
        name = field(x, y, 180, l.name);
        description = field(x + 195, y, 185, l.description);
        day = field(x, y + 42, 85, Integer.toString(l.startDay));
        color = field(x + 95, y + 42, 85, l.color);
        health = field(x + 195, y + 42, 85, Double.toString(l.mobHealthMultiplier));
        damage = field(x + 290, y + 42, 90, Double.toString(l.mobDamageMultiplier));
        speed = field(x, y + 84, 85, Double.toString(l.mobSpeedMultiplier));
        extra = field(x + 95, y + 84, 85, Double.toString(l.extraMobChance));
        playerHealth = field(x + 195, y + 84, 85, Integer.toString(l.playerMaxHealth));
        regeneration = field(x + 290, y + 84, 90, Boolean.toString(l.naturalRegeneration));
        difficulty = field(x, y + 126, 180, l.worldDifficulty == null || l.worldDifficulty.isBlank() ? "none" : l.worldDifficulty);
        mechanics = field(x + 195, y + 126, 185, String.join(",", l.unlockedMechanics));
        creatures = field(x, y + 168, 180, String.join(",", l.unlockedCreatures));
        events = field(x + 195, y + 168, 185, String.join(",", l.unlockedEvents));

        addRenderableWidget(Button.builder(Component.literal("◀ Anterior"), b -> changeStage(-1))
                .bounds(x, height - 34, 105, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Guardar etapa"), b -> saveStage())
                .bounds(x + 135, height - 34, 110, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Siguiente ▶"), b -> changeStage(1))
                .bounds(x + 275, height - 34, 105, 20).build());
    }

    private void initMobsTab() {
        int x = width / 2 - 190;
        mobSearch = field(x, 105, 245, mobFilter);
        addRenderableWidget(Button.builder(Component.literal("Buscar"), b -> {
            rememberMobFields();
            mobFilter = mobSearch.getValue().trim();
            mobPage = 0;
            init();
        }).bounds(x + 252, 105, 75, 20).build());
        addRenderableWidget(Button.builder(Component.literal(allMobs ? "Modo: todos los mobs" : "Modo: selección múltiple"),
                b -> {
                    rememberMobFields();
                    allMobs = !allMobs;
                    if (allMobs) selectedMobIds.clear();
                    init();
                }).bounds(x, 132, 190, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Limpiar selección"), b -> {
            rememberMobFields();
            allMobs = false;
            selectedMobIds.clear();
            init();
        }).bounds(x + 198, 132, 125, 20).build());

        List<ResourceLocation> filtered = filteredMobs();
        int rows = Math.max(3, Math.min(8, (height - 320) / 24));
        int pageSize = rows * 2;
        int pages = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        mobPage = Math.max(0, Math.min(mobPage, pages - 1));
        int from = mobPage * pageSize;
        for (int i = from; i < Math.min(filtered.size(), from + pageSize); i++) {
            ResourceLocation id = filtered.get(i);
            boolean selected = selectedMobIds.contains(id.toString());
            String display = BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString();
            String shortId = id.getPath().length() > 19 ? id.getPath().substring(0, 17) + "…" : id.getPath();
            String label = (selected ? "✓ " : "＋ ") + display + "  [" + shortId + "]";
            int local = i - from;
            int col = local / rows;
            int row = local % rows;
            Button button = Button.builder(Component.literal(label), b -> {
                rememberMobFields();
                allMobs = false;
                if (!selectedMobIds.add(id.toString())) selectedMobIds.remove(id.toString());
                init();
            }).bounds(x + col * 195, 160 + row * 24, 188, 20).build();
            mobChoiceButtons.add(addRenderableWidget(button));
        }
        addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
            rememberMobFields(); mobPage = Math.max(0, mobPage - 1); init();
        }).bounds(width - 116, 132, 30, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
            rememberMobFields(); mobPage = Math.min(pages - 1, mobPage + 1); init();
        }).bounds(width - 80, 132, 30, 20).build());

        LevelConfig l = levels.get(selectedLevel);
        if (!mobFieldsInitialized) {
            blockedValue = String.join(",", blockedSpawnIds);
            unlockedValue = String.join(",", l.unlockedCreatures);
            mobFieldsInitialized = true;
        }
        mobHealth = field(x, height - 148, 85, mobHealthValue);
        mobDamage = field(x + 95, height - 148, 85, mobDamageValue);
        mobSpeed = field(x + 190, height - 148, 85, mobSpeedValue);
        blockedSpawns = field(x, height - 101, 380, blockedValue);
        unlockedSpecials = field(x, height - 54, 380, unlockedValue);

        addRenderableWidget(Button.builder(Component.literal("Aplicar multiplicadores y listas"), b -> saveMobTab())
                .bounds(x, height - 28, 205, 20).build());
        addRenderableWidget(Button.builder(Component.literal(showMobHelp ? "Ocultar información" : "Información"), b -> {
            showMobHelp = !showMobHelp; init();
        }).bounds(x + 215, height - 28, 120, 20).build());
    }

    private List<ResourceLocation> filteredMobs() {
        String query = mobFilter.toLowerCase();
        if (query.isBlank()) return availableMobs;
        return availableMobs.stream().filter(id -> id.toString().toLowerCase().contains(query)
                || BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString().toLowerCase().contains(query)).toList();
    }

    private void initSpecialTab() {
        int x = width / 2 - 190;
        specialId = field(x, 135, 180, "");
        specialName = field(x + 195, 135, 185, "");
        specialBases = field(x, 183, 380, "minecraft:zombie");
        specialWeight = field(x, 231, 85, "0.10");
        specialHealth = field(x + 95, 231, 85, "1.5");
        specialDamage = field(x + 195, 231, 85, "1.2");
        specialSpeed = field(x + 290, 231, 90, "1.1");
        specialAbility = field(x, 279, 380, "none");

        addRenderableWidget(Button.builder(Component.literal("Crear esta criatura especial"), b -> createSpecial())
                .bounds(x, height - 34, 210, 20).build());
        addRenderableWidget(Button.builder(Component.literal(showSpecialHelp ? "Ocultar información" : "Cómo funciona"), b -> {
            showSpecialHelp = !showSpecialHelp; init();
        }).bounds(x + 220, height - 34, 140, 20).build());
    }

    private EditBox field(int x, int y, int w, String value) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.empty());
        box.setValue(value == null ? "" : value);
        addRenderableWidget(box);
        return box;
    }

    private void changeStage(int delta) {
        saveStage();
        selectedLevel = Math.max(0, Math.min(levels.size() - 1, selectedLevel + delta));
        init();
    }

    private void rememberMobFields() {
        if (mobHealth != null) mobHealthValue = mobHealth.getValue();
        if (mobDamage != null) mobDamageValue = mobDamage.getValue();
        if (mobSpeed != null) mobSpeedValue = mobSpeed.getValue();
        if (blockedSpawns != null) blockedValue = blockedSpawns.getValue();
        if (unlockedSpecials != null) unlockedValue = unlockedSpecials.getValue();
    }

    private void saveStage() {
        if (name == null || !connected()) return;
        int i = selectedLevel;
        send("dm stage settings " + i + " name " + clean(name));
        send("dm stage settings " + i + " description " + clean(description));
        send("dm stage settings " + i + " day " + day.getValue());
        send("dm stage settings " + i + " color " + color.getValue());
        send("dm stage settings " + i + " health " + health.getValue());
        send("dm stage settings " + i + " damage " + damage.getValue());
        send("dm stage settings " + i + " speed " + speed.getValue());
        send("dm stage settings " + i + " extra " + extra.getValue());
        send("dm stage settings " + i + " playerHealth " + playerHealth.getValue());
        send("dm stage settings " + i + " regeneration " + regeneration.getValue());
        send("dm stage settings " + i + " difficulty " + difficulty.getValue());
        send("dm stage settings " + i + " mechanics " + listValue(mechanics));
        send("dm stage settings " + i + " creatures " + listValue(creatures));
        send("dm stage settings " + i + " events " + listValue(events));
    }

    private void saveMobTab() {
        rememberMobFields();
        if (!connected()) return;
        String target = allMobs ? "all" : String.join(",", selectedMobIds);
        if (!target.isBlank()) {
            send("dm stage settings " + selectedLevel + " mob " + target + " "
                    + mobHealthValue + " " + mobDamageValue + " " + mobSpeedValue);
        }
        send("dm mobs blocked " + listValue(blockedSpawns));
        send("dm stage settings " + selectedLevel + " creatures " + listValue(unlockedSpecials));
        blockedSpawnIds.clear();
        if (!blockedValue.isBlank()) for (String id : blockedValue.split(",")) if (!id.isBlank()) blockedSpawnIds.add(id.trim());
    }

    private void createSpecial() {
        if (specialId == null || !connected()) return;
        send("dm creature add " + specialId.getValue().trim() + " " + clean(specialName) + " "
                + listValue(specialBases) + " " + specialWeight.getValue() + " " + specialHealth.getValue()
                + " " + specialDamage.getValue() + " " + specialSpeed.getValue() + " " + specialAbility.getValue().trim());
        specialId.setValue("");
        specialName.setValue("");
    }

    private boolean connected() {
        return Minecraft.getInstance().player != null && Minecraft.getInstance().player.connection != null;
    }

    private String clean(EditBox box) {
        return box.getValue().trim().replace(' ', '_');
    }

    private String listValue(EditBox box) {
        String value = box.getValue().trim().replace(" ", "");
        return value.isEmpty() ? "-" : value;
    }

    private void send(String command) {
        Minecraft.getInstance().player.connection.sendCommand(command);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        graphics.fill(12, 4, width - 12, height - 4, 0xD91B1B24);
        graphics.fill(width / 2 - 195, 35, width / 2 + 195, height - 6, 0xB022222D);
        if (levels.isEmpty()) {
            graphics.drawCenteredString(font, "No se pudieron cargar las etapas del servidor.", width / 2, height / 2, 0xFFFF5555);
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        graphics.drawCenteredString(font, "Editor de dificultad · " + levels.get(selectedLevel).name, width / 2, 40, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "Etapa " + (selectedLevel + 1) + " / " + levels.size(), width / 2, 58, 0xFFFFCC55);
        int x = width / 2 - 190;

        if (tab == 0) {
            drawLabel(graphics, "Nombre de etapa", x, 88); drawLabel(graphics, "Descripción", x + 195, 88);
            drawLabel(graphics, "Día inicial", x, 130); drawLabel(graphics, "Color HUD", x + 95, 130);
            drawLabel(graphics, "Vida global x", x + 195, 130); drawLabel(graphics, "Daño global x", x + 290, 130);
            drawLabel(graphics, "Velocidad global x", x, 172); drawLabel(graphics, "Prob. extra (0-1)", x + 95, 172);
            drawLabel(graphics, "Vida jugador", x + 195, 172); drawLabel(graphics, "Regeneración true/false", x + 290, 172);
            drawLabel(graphics, "Dificultad", x, 214); drawLabel(graphics, "IDs de mecánicas", x + 195, 214);
            drawLabel(graphics, "Criaturas desbloqueadas", x, 256); drawLabel(graphics, "Eventos desbloqueados", x + 195, 256);
            graphics.drawString(font, "Multiplicadores: 1.0 = normal · 1.5 = 50% más · 2.0 = doble", x, height - 54, 0xFFCCCCCC);
        } else if (tab == 1) {
            drawLabel(graphics, "Busca por nombre o ID de entidad", x, 91);
            graphics.drawString(font, allMobs ? "Se aplicará a todos los mobs." : "Seleccionados: " + selectedMobIds.size() + " · Pulsa cada mob para marcarlo.",
                    x, 156, 0xFFFFD477);
            List<ResourceLocation> filtered = filteredMobs();
            int rows = Math.max(3, Math.min(8, (height - 320) / 24));
            int pages = Math.max(1, (filtered.size() + rows * 2 - 1) / (rows * 2));
            graphics.drawString(font, "Página " + (mobPage + 1) + "/" + pages + " · " + filtered.size() + " mobs encontrados", width - 190, 118, 0xFFBBBBBB);
            drawLabel(graphics, "Vida x", x, height - 165);
            drawLabel(graphics, "Daño x", x + 95, height - 165);
            drawLabel(graphics, "Velocidad x", x + 190, height - 165);
            drawLabel(graphics, "Bloquear aparición natural (IDs separados por comas)", x, height - 118);
            drawLabel(graphics, "Criaturas especiales activas en esta etapa (IDs separados por comas)", x, height - 71);
            if (showMobHelp) {
                graphics.fill(x - 5, height - 225, x + 385, height - 174, 0xF0223344);
                graphics.drawString(font, "Selecciona uno o varios mobs de la lista.", x + 3, height - 216, 0xFFFFFFFF);
                graphics.drawString(font, "Usa «Modo: todos» para cambiar los valores globales.", x + 3, height - 202, 0xFFFFFFFF);
                graphics.drawString(font, "El bloqueo evita nuevas apariciones naturales; no", x + 3, height - 188, 0xFFFFFFFF);
                graphics.drawString(font, "borra mobs existentes ni afecta a huevos/spawners.", x + 3, height - 176, 0xFFFFFFFF);
            }
        } else {
            graphics.drawCenteredString(font, "Crear variantes especiales de mobs existentes", width / 2, 83, 0xFFFFCC55);
            graphics.drawString(font, "Puedes crear tantas variantes como quieras: usa un ID distinto para cada una.", x, 108, 0xFFCCCCCC);
            drawLabel(graphics, "ID único (ej. sombra)", x, 120); drawLabel(graphics, "Nombre visible", x + 195, 120);
            drawLabel(graphics, "Mobs base (IDs separados por comas)", x, 168);
            drawLabel(graphics, "Probabilidad 0-1", x, 216); drawLabel(graphics, "Vida x", x + 95, 216);
            drawLabel(graphics, "Daño x", x + 195, 216); drawLabel(graphics, "Velocidad x", x + 290, 216);
            drawLabel(graphics, "Habilidad: none / infected_aura / low_health_rage", x, 264);
            if (showSpecialHelp) {
                graphics.fill(x - 5, 315, x + 385, 375, 0xF0223344);
                graphics.drawString(font, "Cada variante necesita un ID corto diferente.", x + 3, 324, 0xFFFFFFFF);
                graphics.drawString(font, "Puedes usar varios mobs base separados por comas.", x + 3, 340, 0xFFFFFFFF);
                graphics.drawString(font, "Después activa su ID en la pestaña Mobs.", x + 3, 356, 0xFFFFFFFF);
            }
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    private void drawLabel(GuiGraphics graphics, String text, int x, int y) {
        graphics.drawString(font, text, x, y, 0xFFE0E0E0);
    }
}
