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

/** Server-backed editor for the stage selected with /dm stage settings. */
public final class DifficultyConfigScreen extends Screen {
    private final List<LevelConfig> levels = new ArrayList<>();
    private int selectedLevel;
    private EditBox name, description, day, color, health, damage, speed, extra;
    private EditBox playerHealth, regeneration, difficulty, mechanics, creatures, events;

    public DifficultyConfigScreen(int selectedIndex, String levelsJson) {
        super(Component.literal("mi_mod · Stage settings"));
        try {
            JsonArray array = JsonParser.parseString(levelsJson).getAsJsonArray();
            for (var element : array) {
                LevelConfig level = new Gson().fromJson(element, LevelConfig.class);
                if (level != null) levels.add(level);
            }
        } catch (Exception ignored) {
            // The screen will show a readable error if the server data cannot be parsed.
        }
        selectedLevel = Math.max(0, Math.min(selectedIndex, Math.max(0, levels.size() - 1)));
    }

    @Override
    protected void init() {
        clearWidgets();
        if (levels.isEmpty()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(width / 2 - 40, height - 32, 80, 20).build());
            return;
        }

        int left = width / 2 - 190;
        int top = 65;
        name = field(left, top, 180, "Stage name", levels.get(selectedLevel).name);
        description = field(left + 195, top, 185, "Description (_ = spaces)", levels.get(selectedLevel).description);
        day = field(left, top + 39, 85, "Start day", Integer.toString(levels.get(selectedLevel).startDay));
        color = field(left + 95, top + 39, 85, "Color", levels.get(selectedLevel).color);
        health = field(left + 195, top + 39, 85, "Mob health", Double.toString(levels.get(selectedLevel).mobHealthMultiplier));
        damage = field(left + 290, top + 39, 90, "Mob damage", Double.toString(levels.get(selectedLevel).mobDamageMultiplier));
        speed = field(left, top + 78, 85, "Mob speed", Double.toString(levels.get(selectedLevel).mobSpeedMultiplier));
        extra = field(left + 95, top + 78, 85, "Extra mobs (0-1)", Double.toString(levels.get(selectedLevel).extraMobChance));
        playerHealth = field(left + 195, top + 78, 85, "Player health", Integer.toString(levels.get(selectedLevel).playerMaxHealth));
        regeneration = field(left + 290, top + 78, 90, "Regen true/false", Boolean.toString(levels.get(selectedLevel).naturalRegeneration));
        difficulty = field(left, top + 117, 180, "World difficulty (none/easy/normal/hard)",
                levels.get(selectedLevel).worldDifficulty == null || levels.get(selectedLevel).worldDifficulty.isBlank()
                        ? "none" : levels.get(selectedLevel).worldDifficulty);
        mechanics = field(left, top + 156, 380, "Mechanic IDs (comma separated)", String.join(",", levels.get(selectedLevel).unlockedMechanics));
        creatures = field(left, top + 195, 180, "Creature IDs", String.join(",", levels.get(selectedLevel).unlockedCreatures));
        events = field(left + 195, top + 195, 185, "Event IDs", String.join(",", levels.get(selectedLevel).unlockedEvents));

        int buttonY = height - 34;
        addRenderableWidget(Button.builder(Component.literal("Previous"), b -> changeStage(-1))
                .bounds(left, buttonY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Next"), b -> changeStage(1))
                .bounds(left + 96, buttonY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Save changes"), b -> save())
                .bounds(left + 195, buttonY, 110, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width - 90, 8, 80, 20).build());
    }

    private EditBox field(int x, int y, int w, String hint, String value) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.literal(hint));
        box.setHint(Component.literal(hint));
        box.setValue(value == null ? "" : value);
        addRenderableWidget(box);
        return box;
    }

    private void changeStage(int delta) {
        save();
        selectedLevel = Math.max(0, Math.min(levels.size() - 1, selectedLevel + delta));
        clearWidgets();
        init();
    }

    private void save() {
        if (Minecraft.getInstance().player == null || Minecraft.getInstance().player.connection == null) return;
        send("name", textValue(name));
        send("description", textValue(description));
        send("day", day.getValue());
        send("color", color.getValue());
        send("health", health.getValue());
        send("damage", damage.getValue());
        send("speed", speed.getValue());
        send("extra", extra.getValue());
        send("playerHealth", playerHealth.getValue());
        send("regeneration", regeneration.getValue());
        send("difficulty", difficulty.getValue());
        send("mechanics", listValue(mechanics));
        send("creatures", listValue(creatures));
        send("events", listValue(events));
    }

    private String textValue(EditBox box) {
        return box.getValue().trim().replace(' ', '_');
    }

    private String listValue(EditBox box) {
        String value = box.getValue().trim().replace(" ", "");
        return value.isEmpty() ? "-" : value;
    }

    private void send(String field, String value) {
        if (value == null || value.isBlank()) return;
        Minecraft.getInstance().player.connection.sendCommand(
                "dm stage settings " + selectedLevel + " " + field + " " + value);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, title, width / 2, 18, 0xFFFFFF);
        if (levels.isEmpty()) {
            graphics.drawCenteredString(font, "Could not load stage settings from the server.", width / 2, height / 2, 0xFF5555);
        } else {
            graphics.drawCenteredString(font, "Stage " + selectedLevel + " / " + (levels.size() - 1)
                    + " · " + levels.get(selectedLevel).name, width / 2, 39, 0xFFCC55);
            graphics.drawString(font, "Edit the fields and press Save changes. Lists accept comma-separated IDs.", width / 2 - 190, 52, 0xCCCCCC);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }
}
