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
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Clear, tabbed server-backed editor for /dm stage settings. */
public final class DifficultyConfigScreen extends Screen {
    private final List<LevelConfig> levels = new ArrayList<>();
    private int selectedLevel;
    private int tab = 0;

    private EditBox name, description, day, color, health, damage, speed, extra;
    private EditBox playerHealth, regeneration, difficulty, mechanics, creatures, events;
    private EditBox mobTarget, mobHealth, mobDamage, mobSpeed, blockedSpawns, unlockedSpecials;
    private EditBox specialId, specialName, specialBases, specialWeight, specialHealth, specialDamage, specialSpeed, specialAbility;
    private final List<String> blockedSpawnIds = new ArrayList<>();

    public DifficultyConfigScreen(int selectedIndex, String levelsJson, String blockedSpawnsJson) {
        super(Component.literal("mi_mod · Editor de etapas"));
        try {
            JsonArray array = JsonParser.parseString(levelsJson).getAsJsonArray();
            for (var element : array) {
                LevelConfig level = new Gson().fromJson(element, LevelConfig.class);
                if (level != null) levels.add(level);
            }
        } catch (Exception ignored) {
            // A readable error is shown if the server data cannot be parsed.
        }
        try {
            var blocked = JsonParser.parseString(blockedSpawnsJson).getAsJsonArray();
            for (var element : blocked) if (element.isJsonPrimitive()) blockedSpawnIds.add(element.getAsString());
        } catch (Exception ignored) {}
        selectedLevel = Math.max(0, Math.min(selectedIndex, Math.max(0, levels.size() - 1)));
    }

    @Override
    protected void init() {
        clearWidgets();
        if (levels.isEmpty()) {
            addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                    .bounds(width / 2 - 40, height - 32, 80, 20).build());
            return;
        }

        addRenderableWidget(Button.builder(Component.literal("1 · Etapa"), b -> switchTab(0))
                .bounds(width / 2 - 185, 8, 115, 20).build());
        addRenderableWidget(Button.builder(Component.literal("2 · Mobs y apariciones"), b -> switchTab(1))
                .bounds(width / 2 - 65, 8, 155, 20).build());
        addRenderableWidget(Button.builder(Component.literal("3 · Mob especial"), b -> switchTab(2))
                .bounds(width / 2 + 95, 8, 105, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                .bounds(width - 62, 34, 55, 20).build());

        if (tab == 0) initStageTab();
        else if (tab == 1) initMobsTab();
        else initSpecialTab();
    }

    private void switchTab(int next) {
        saveCurrentTab();
        tab = next;
        init();
    }

    private void initStageTab() {
        int x = width / 2 - 190;
        int y = 100;
        LevelConfig l = levels.get(selectedLevel);
        name = field(x, y, 180, "Nombre de la etapa", l.name);
        description = field(x + 195, y, 185, "Descripción corta", l.description);
        day = field(x, y + 42, 85, "Día de inicio", Integer.toString(l.startDay));
        color = field(x + 95, y + 42, 85, "Color de la barra", l.color);
        health = field(x + 195, y + 42, 85, "Vida global de mobs", Double.toString(l.mobHealthMultiplier));
        damage = field(x + 290, y + 42, 90, "Daño global de mobs", Double.toString(l.mobDamageMultiplier));
        speed = field(x, y + 84, 85, "Velocidad global", Double.toString(l.mobSpeedMultiplier));
        extra = field(x + 95, y + 84, 85, "Prob. mob extra (0-1)", Double.toString(l.extraMobChance));
        playerHealth = field(x + 195, y + 84, 85, "Vida máx. jugador", Integer.toString(l.playerMaxHealth));
        regeneration = field(x + 290, y + 84, 90, "Regeneración true/false", Boolean.toString(l.naturalRegeneration));
        difficulty = field(x, y + 126, 180, "Dificultad: none/easy/normal/hard",
                l.worldDifficulty == null || l.worldDifficulty.isBlank() ? "none" : l.worldDifficulty);
        mechanics = field(x + 195, y + 126, 185, "IDs de mecánicas (separados por comas)", String.join(",", l.unlockedMechanics));
        creatures = field(x, y + 168, 180, "IDs de criaturas desbloqueadas", String.join(",", l.unlockedCreatures));
        events = field(x + 195, y + 168, 185, "IDs de eventos desbloqueados", String.join(",", l.unlockedEvents));

        addRenderableWidget(Button.builder(Component.literal("◀ Etapa anterior"), b -> changeStage(-1))
                .bounds(x, height - 34, 105, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Guardar etapa"), b -> saveStage())
                .bounds(x + 135, height - 34, 110, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Etapa siguiente ▶"), b -> changeStage(1))
                .bounds(x + 275, height - 34, 105, 20).build());
    }

    private void initMobsTab() {
        int x = width / 2 - 190;
        int y = 125;
        LevelConfig l = levels.get(selectedLevel);
        mobTarget = field(x, y, 180, "ID(s) de mob o all", "all");
        mobHealth = field(x + 195, y, 85, "Multiplicador de vida", Double.toString(l.mobHealthMultiplier));
        mobDamage = field(x + 290, y, 90, "Multiplicador de daño", Double.toString(l.mobDamageMultiplier));
        mobSpeed = field(x, y + 48, 180, "Multiplicador de velocidad", Double.toString(l.mobSpeedMultiplier));
        blockedSpawns = field(x + 195, y + 48, 185, "Bloquear apariciones naturales", String.join(",", blockedSpawnIds));
        unlockedSpecials = field(x, y + 96, 380, "IDs especiales que se activan en esta etapa", String.join(",", l.unlockedCreatures));

        addRenderableWidget(Button.builder(Component.literal("Aplicar cambios de mobs"), b -> saveMobTab())
                .bounds(x, height - 34, 180, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Ver ayuda"), b -> showMobHelp())
                .bounds(x + 195, height - 34, 90, 20).build());
    }

    private void initSpecialTab() {
        int x = width / 2 - 190;
        int y = 125;
        specialId = field(x, y, 180, "ID único (ej. sombra)", "");
        specialName = field(x + 195, y, 185, "Nombre visible", "");
        specialBases = field(x, y + 48, 380, "Mobs base (IDs separados por comas)", "minecraft:zombie");
        specialWeight = field(x, y + 96, 85, "Probabilidad (0-1)", "0.10");
        specialHealth = field(x + 95, y + 96, 85, "Vida x", "1.5");
        specialDamage = field(x + 195, y + 96, 85, "Daño x", "1.2");
        specialSpeed = field(x + 290, y + 96, 90, "Velocidad x", "1.1");
        specialAbility = field(x, y + 144, 380, "Habilidad: none / infected_aura / low_health_rage", "none");

        addRenderableWidget(Button.builder(Component.literal("Crear / actualizar criatura especial"), b -> createSpecial())
                .bounds(x, height - 34, 245, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Ver ayuda"), b -> showSpecialHelp())
                .bounds(x + 260, height - 34, 90, 20).build());
    }

    private EditBox field(int x, int y, int w, String hint, String value) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.literal(hint));
        box.setHint(Component.literal(hint));
        box.setValue(value == null ? "" : value);
        addRenderableWidget(box);
        return box;
    }

    private void changeStage(int delta) {
        saveStage();
        selectedLevel = Math.max(0, Math.min(levels.size() - 1, selectedLevel + delta));
        init();
    }

    private void saveCurrentTab() {
        if (tab == 0 && name != null) saveStage();
        else if (tab == 1 && mobTarget != null) saveMobTab();
    }

    private void saveStage() {
        if (name == null || !connected()) return;
        send("dm stage settings " + selectedLevel + " name " + clean(name));
        send("dm stage settings " + selectedLevel + " description " + clean(description));
        send("dm stage settings " + selectedLevel + " day " + day.getValue());
        send("dm stage settings " + selectedLevel + " color " + color.getValue());
        send("dm stage settings " + selectedLevel + " health " + health.getValue());
        send("dm stage settings " + selectedLevel + " damage " + damage.getValue());
        send("dm stage settings " + selectedLevel + " speed " + speed.getValue());
        send("dm stage settings " + selectedLevel + " extra " + extra.getValue());
        send("dm stage settings " + selectedLevel + " playerHealth " + playerHealth.getValue());
        send("dm stage settings " + selectedLevel + " regeneration " + regeneration.getValue());
        send("dm stage settings " + selectedLevel + " difficulty " + difficulty.getValue());
        send("dm stage settings " + selectedLevel + " mechanics " + listValue(mechanics));
        send("dm stage settings " + selectedLevel + " creatures " + listValue(creatures));
        send("dm stage settings " + selectedLevel + " events " + listValue(events));
    }

    private void saveMobTab() {
        if (mobTarget == null || !connected()) return;
        send("dm stage settings " + selectedLevel + " mob " + mobTarget.getValue().trim() + " "
                + mobHealth.getValue() + " " + mobDamage.getValue() + " " + mobSpeed.getValue());
        send("dm mobs blocked " + listValue(blockedSpawns));
        send("dm stage settings " + selectedLevel + " creatures " + listValue(unlockedSpecials));
    }

    private void createSpecial() {
        if (specialId == null || !connected()) return;
        send("dm creature add " + specialId.getValue().trim() + " " + clean(specialName) + " "
                + listValue(specialBases) + " " + specialWeight.getValue() + " " + specialHealth.getValue()
                + " " + specialDamage.getValue() + " " + specialSpeed.getValue() + " " + specialAbility.getValue().trim());
    }

    private void showMobHelp() {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.literal(
                    "MOBS: usa 'all' para aplicar los multiplicadores a todos, o uno/varios IDs como minecraft:zombie,minecraft:skeleton. "
                    + "Las excepciones individuales no cambian al editar 'all'. La lista de bloqueo solo impide nuevas apariciones naturales; no elimina mobs existentes. Reinicia el mundo para aplicar el bloqueo."),
                    false);
        }
    }

    private void showSpecialHelp() {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.literal(
                    "CRIATURAS ESPECIALES: crea una variante de mobs existentes. Después, vuelve a la pestaña Mobs y añade su ID a 'IDs especiales' para desbloquear su aparición en esta etapa. Probabilidad 0 = nunca aparece; 0.1 = 10% por mob compatible."),
                    false);
        }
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
        if (levels.isEmpty()) {
            graphics.drawCenteredString(font, "No se pudieron cargar las etapas desde el servidor.", width / 2, height / 2, 0xFF5555);
            super.render(graphics, mouseX, mouseY, delta);
            return;
        }
        graphics.drawCenteredString(font, "Configuración de dificultad · " + levels.get(selectedLevel).name,
                width / 2, 39, 0xFFFFFF);
        graphics.drawCenteredString(font, "Etapa " + (selectedLevel + 1) + " de " + levels.size()
                + " · Índice de comandos: " + selectedLevel, width / 2, 57, 0xFFCC55);

        int x = width / 2 - 190;
        if (tab == 0) {
            graphics.drawString(font, "ETAPA: ajustes generales y desbloqueos acumulativos.", x, 73, 0xCCCCCC);
            label(graphics, "Nombre", x, 89); label(graphics, "Descripción", x + 195, 89);
            label(graphics, "Día inicial", x, 131); label(graphics, "Color", x + 95, 131);
            label(graphics, "Vida global", x + 195, 131); label(graphics, "Daño global", x + 290, 131);
            label(graphics, "Velocidad global", x, 173); label(graphics, "Prob. extra 0-1", x + 95, 173);
            label(graphics, "Vida jugador", x + 195, 173); label(graphics, "Regeneración true/false", x + 290, 173);
            label(graphics, "Dificultad del mundo", x, 215); label(graphics, "IDs de mecánicas", x + 195, 215);
            label(graphics, "IDs de criaturas", x, 257); label(graphics, "IDs de eventos", x + 195, 257);
            graphics.drawString(font, "Multiplicadores: 1.0 = normal · 1.5 = +50% · 2.0 = doble", x, height - 52, 0xAAAAAA);
        } else if (tab == 1) {
            graphics.drawCenteredString(font, "MOBS Y APARICIONES", width / 2, 80, 0xFFCC55);
            graphics.drawString(font, "Pon 'all' para todos o uno/varios IDs separados por comas.", x, 96, 0xCCCCCC);
            label(graphics, "Objetivo: all o IDs (ej. minecraft:zombie,minecraft:skeleton)", x, 114);
            label(graphics, "Vida x", x + 195, 114); label(graphics, "Daño x", x + 290, 114);
            label(graphics, "Velocidad", x, 162); label(graphics, "Lista de mobs que no aparecerán naturalmente", x + 195, 162);
            label(graphics, "IDs especiales desbloqueados en esta etapa", x, 210);
            graphics.drawString(font, "El bloqueo impide nuevas apariciones naturales; no elimina mobs existentes.", x, 251, 0xFFAA77);
            graphics.drawString(font, "Reinicia el mundo/servidor para aplicar cambios de aparición.", x, 263, 0xFFAA77);
        } else {
            graphics.drawCenteredString(font, "CREAR UNA CRIATURA ESPECIAL", width / 2, 80, 0xFFCC55);
            graphics.drawString(font, "Define una variante de un mob existente; no crea un modelo nuevo.", x, 96, 0xCCCCCC);
            graphics.drawString(font, "Después desbloquea su ID en la pestaña Mobs para que pueda aparecer.", x, 108, 0xCCCCCC);
            label(graphics, "ID único (sin espacios)", x, 114); label(graphics, "Nombre visible", x + 195, 114);
            label(graphics, "Mobs base (IDs separados por comas)", x, 162);
            label(graphics, "Probabilidad 0-1", x, 210); label(graphics, "Vida x", x + 95, 210);
            label(graphics, "Daño x", x + 195, 210); label(graphics, "Velocidad x", x + 290, 210);
            label(graphics, "Habilidad integrada", x, 258);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }

    private void label(GuiGraphics graphics, String text, int x, int y) {
        graphics.drawString(font, text, x, y, 0xAAAAAA);
    }
}
