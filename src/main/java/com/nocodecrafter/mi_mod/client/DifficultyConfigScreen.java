package com.nocodecrafter.mi_mod.client;

import com.nocodecrafter.mi_mod.config.GeneralConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Client editor. All changes are sent to the authoritative server through permission-checked commands. */
public final class DifficultyConfigScreen extends Screen {
    private int selectedLevel;
    private final List<EditBox> fields = new ArrayList<>();
    private EditBox name, description, day, color, health, damage, speed, extra, playerHealth;
    private EditBox mechanics, creatures, events, regeneration, difficulty, stageCount;
    private int page;

    public DifficultyConfigScreen() {
        super(Component.translatable("screen.mi_mod.config"));
    }

    @Override
    protected void init() {
        fields.clear();
        int left = width / 2 - 190;
        int top = 62;
        if (page == 0) {
            name = field(left, top, 180, "Nombre (sin espacios; usa _)");
            description = field(left + 195, top, 185, "Descripción (usa _)");
            day = field(left, top + 48, 85, "Día inicial");
            color = field(left + 95, top + 48, 85, "Color");
            health = field(left + 195, top + 48, 85, "Vida mob");
            damage = field(left + 290, top + 48, 90, "Daño mob");
            speed = field(left, top + 96, 85, "Velocidad");
            extra = field(left + 95, top + 96, 85, "Extra (0-1)");
            playerHealth = field(left + 195, top + 96, 85, "Vida jugador");
            regeneration = field(left + 290, top + 96, 90, "Regeneración true/false");
            difficulty = field(left, top + 144, 180, "Dificultad: EASY/NORMAL/HARD/ninguna");
            addRenderableWidget(Button.builder(Component.literal("Anterior"), b -> changeLevel(-1)).bounds(left, top + 195, 90, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Siguiente"), b -> changeLevel(1)).bounds(left + 96, top + 195, 90, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Guardar nivel"), b -> saveLevel()).bounds(left + 195, top + 195, 185, 20).build());
        } else if (page == 1) {
            mechanics = field(left, top, 380, "Desbloqueos de mecánicas (id1,id2; - para vaciar)");
            events = field(left, top + 75, 380, "Desbloqueos de eventos (id1,id2)");
            addRenderableWidget(Button.builder(Component.literal("Guardar desbloqueos"), b -> saveUnlocks()).bounds(left, top + 125, 180, 20).build());
        } else if (page == 2) {
            int y = top;
            for (String mechanic : GeneralConfig.Mechanics.NAMES) {
                final String id = mechanic;
                addRenderableWidget(Button.builder(Component.literal("Activar " + id), b -> send("dificultad mecanica " + id + " true"))
                        .bounds(left, y, 185, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Desactivar " + id), b -> send("dificultad mecanica " + id + " false"))
                        .bounds(left + 195, y, 185, 20).build());
                y += 30;
            }
        } else if (page == 3) {
            creatures = field(left, top + 85, 380, "IDs: stalker,armored,infected,frenzied");
            addRenderableWidget(Button.builder(Component.literal("Guardar criaturas del nivel"), b -> sendField("criaturas", creatures, "-"))
                    .bounds(left, top + 130, 220, 20).build());
        } else {
            stageCount = field(left, top + 35, 120, "Etapas (1-20)");
            addRenderableWidget(Button.builder(Component.literal("Aplicar cantidad"), b -> {
                String value = stageCount.getValue().trim();
                if (value.matches("\\d{1,2}")) send("dificultad cantidad " + value);
            }).bounds(left, top + 80, 150, 20).build());
        }
        int navY = height - 42;
        int navLeft = width / 2 - 235;
        addRenderableWidget(Button.builder(Component.literal("Niveles"), b -> setPage(0)).bounds(navLeft, navY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Desbloq."), b -> setPage(1)).bounds(navLeft + 95, navY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Mecánicas"), b -> setPage(2)).bounds(navLeft + 190, navY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Criaturas"), b -> setPage(3)).bounds(navLeft + 285, navY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Etapas"), b -> setPage(4)).bounds(navLeft + 380, navY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width - 90, 8, 80, 20).build());
    }

    private EditBox field(int x, int y, int w, String hint) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.literal(hint));
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        fields.add(box);
        return box;
    }

    private void setPage(int value) { page = value; clearWidgets(); init(); }
    private void changeLevel(int delta) { selectedLevel = Math.max(0, selectedLevel + delta); clearWidgets(); init(); }

    private void saveLevel() {
        sendField("nombre", name, "Nivel");
        sendField("descripcion", description, "Sin_descripcion");
        sendField("dia", day, "0");
        sendField("color", color, "WHITE");
        sendField("vida", health, "1.0");
        sendField("danio", damage, "1.0");
        sendField("velocidad", speed, "1.0");
        sendField("extra", extra, "0.0");
        sendField("vidaJugador", playerHealth, "20");
        sendField("regeneracion", regeneration, "true");
        sendField("dificultad", difficulty, "ninguna");
    }

    private void saveUnlocks() {
        sendField("mecanicas", mechanics, "-");
        sendField("eventos", events, "-");
    }

    private void sendField(String key, EditBox box, String fallback) {
        String value = box.getValue().trim();
        if (value.isEmpty()) return;
        if (key.equals("mecanicas") || key.equals("criaturas") || key.equals("eventos")) {
            value = value.replace(" ", "");
        } else {
            value = value.replace(' ', '_');
        }
        send("dificultad nivel " + selectedLevel + " " + key + " " + value);
    }

    private void send(String command) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.player.connection != null) {
            client.player.connection.sendCommand(command);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, title, width / 2, 18, 0xFFFFFF);
        graphics.drawCenteredString(font, Component.literal("Editor de dificultad · Nivel seleccionado: " + (selectedLevel + 1)), width / 2, 38, 0xAAAAAA);
        if (page == 0) {
            graphics.drawString(font, "Rellena solo los campos que quieras cambiar y pulsa Guardar nivel.", width / 2 - 190, 48, 0xCCCCCC);
        } else if (page == 1) {
            graphics.drawString(font, "Escribe IDs separados por comas; usa - para vaciar una lista.", width / 2 - 190, 48, 0xCCCCCC);
        } else if (page == 2) {
            graphics.drawString(font, "Los cambios se aplican en el servidor; necesitas permisos de administrador.", width / 2 - 190, 48, 0xCCCCCC);
        } else if (page == 3) {
            graphics.drawString(font, "stalker: más velocidad (zombi, husk, ahogado).", width / 2 - 190, 50, 0xCCCCCC);
            graphics.drawString(font, "armored: más vida y resistencia (zombi, husk, esqueleto).", width / 2 - 190, 63, 0xCCCCCC);
            graphics.drawString(font, "infected: aura de veneno (zombi, ahogado, araña de cueva).", width / 2 - 190, 76, 0xCCCCCC);
            graphics.drawString(font, "frenzied: más daño y furia al tener poca vida.", width / 2 - 190, 89, 0xCCCCCC);
            graphics.drawString(font, "Los desbloqueos se acumulan desde los niveles anteriores.", width / 2 - 190, 102, 0xCCCCCC);
        } else {
            graphics.drawString(font, "Aumentar crea nuevas etapas más difíciles a partir de la última.", width / 2 - 190, 112, 0xCCCCCC);
            graphics.drawString(font, "Reducir elimina las últimas etapas. Rango permitido: 1-20.", width / 2 - 190, 128, 0xCCCCCC);
            graphics.drawString(font, "Solo administradores pueden aplicar este cambio.", width / 2 - 190, 144, 0xCCCCCC);
        }
        super.render(graphics, mouseX, mouseY, delta);
    }
}
