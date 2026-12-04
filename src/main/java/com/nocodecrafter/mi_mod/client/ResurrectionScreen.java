package com.nocodecrafter.mi_mod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.nocodecrafter.mi_mod.network.ResurrectPlayerPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Simple paginated selector for online players who have been eliminated. */
public final class ResurrectionScreen extends Screen {
    private static final int PAGE_SIZE = 7;
    private final List<PlayerEntry> players = new ArrayList<>();
    private int page;

    public ResurrectionScreen(String playersJson) {
        super(Component.translatable("screen.mi_mod.resurrection.title"));
        try {
            JsonArray array = JsonParser.parseString(playersJson).getAsJsonArray();
            for (JsonElement element : array) {
                var object = element.getAsJsonObject();
                players.add(new PlayerEntry(
                        object.get("uuid").getAsString(),
                        object.get("name").getAsString()
                ));
            }
        } catch (RuntimeException ignored) {
            players.clear();
        }
    }

    @Override
    protected void init() {
        clearWidgets();
        int panelWidth = Math.min(420, width - 24);
        int x = (width - panelWidth) / 2;
        int pages = Math.max(1, (players.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * PAGE_SIZE;
        int to = Math.min(players.size(), from + PAGE_SIZE);

        for (int i = from; i < to; i++) {
            PlayerEntry entry = players.get(i);
            int y = 82 + (i - from) * 23;
            addRenderableWidget(Button.builder(Component.literal(entry.name()), button -> choose(entry))
                    .bounds(x + 12, y, panelWidth - 24, 20).build());
        }

        addRenderableWidget(Button.builder(Component.translatable("screen.mi_mod.previous"), button -> {
            page = Math.max(0, page - 1);
            init();
        }).bounds(x + 12, height - 34, 76, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.mi_mod.next"), button -> {
            page = Math.min(pages - 1, page + 1);
            init();
        }).bounds(x + 94, height - 34, 76, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.mi_mod.close"), button -> onClose())
                .bounds(x + panelWidth - 88, height - 34, 76, 20).build());
    }

    private void choose(PlayerEntry entry) {
        ClientPlayNetworking.send(new ResurrectPlayerPayload(entry.uuid()));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(420, width - 24);
        int x = (width - panelWidth) / 2;
        graphics.fill(x, 30, x + panelWidth, height - 8, 0xE51B1B24);
        graphics.drawCenteredString(font, Component.translatable("screen.mi_mod.resurrection.title"),
                width / 2, 39, 0xFFFFFFFF);
        graphics.drawCenteredString(font, Component.translatable("screen.mi_mod.resurrection.description"),
                width / 2, 58, 0xFFCCCCCC);
        int pages = Math.max(1, (players.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        graphics.drawString(font, Component.translatable("screen.mi_mod.resurrection.count", players.size(), page + 1, pages),
                x + 12, height - 27, 0xFFCCCCCC);
        super.render(graphics, mouseX, mouseY, delta);
    }

    private record PlayerEntry(String uuid, String name) {}
}
