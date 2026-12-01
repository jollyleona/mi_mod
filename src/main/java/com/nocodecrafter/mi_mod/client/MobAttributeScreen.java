package com.nocodecrafter.mi_mod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Searchable selector for vanilla and modded entity types. */
public final class MobAttributeScreen extends Screen {
    private final List<ResourceLocation> mobs = new ArrayList<>();
    private String filter = "";
    private int page;
    private EditBox search;

    public MobAttributeScreen() {
        super(Component.literal("mi_mod · Selector de mobs"));
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            var type = BuiltInRegistries.ENTITY_TYPE.get(id);
            if (type != null && type.getCategory() != MobCategory.MISC) mobs.add(id);
        }
        mobs.sort(Comparator.comparing(id -> BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString().toLowerCase()));
    }

    @Override
    protected void init() {
        clearWidgets();
        int panelWidth = Math.min(520, width - 24);
        int x = (width - panelWidth) / 2;
        search = new EditBox(font, x + 10, 52, panelWidth - 110, 20, Component.literal("Buscar"));
        search.setValue(filter);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Buscar"), b -> {
            filter = search.getValue().trim().toLowerCase();
            page = 0;
            init();
        }).bounds(x + panelWidth - 92, 52, 82, 20).build());

        List<ResourceLocation> filtered = filtered();
        int pageSize = 20;
        int pages = Math.max(1, (filtered.size() + pageSize - 1) / pageSize);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * pageSize;
        for (int i = from; i < Math.min(filtered.size(), from + pageSize); i++) {
            ResourceLocation id = filtered.get(i);
            int local = i - from;
            int col = local / 10;
            int row = local % 10;
            String name = BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString();
            String label = name + " [" + id + "]";
            if (label.length() > 42) label = name + " [" + id.getNamespace() + ":" + id.getPath().substring(0, Math.min(12, id.getPath().length())) + "…]";
            addRenderableWidget(Button.builder(Component.literal(label), b -> choose(id))
                    .bounds(x + 10 + col * ((panelWidth - 24) / 2 + 4), 82 + row * 22, (panelWidth - 28) / 2, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("◀"), b -> { page = Math.max(0, page - 1); init(); })
                .bounds(x + 10, height - 34, 32, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▶"), b -> { page = Math.min(pages - 1, page + 1); init(); })
                .bounds(x + 48, height - 34, 32, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                .bounds(width - 72, height - 34, 62, 20).build());
    }

    private List<ResourceLocation> filtered() {
        if (filter.isBlank()) return mobs;
        return mobs.stream().filter(id -> id.toString().toLowerCase().contains(filter)
                || BuiltInRegistries.ENTITY_TYPE.get(id).getDescription().getString().toLowerCase().contains(filter)).toList();
    }

    private void choose(ResourceLocation id) {
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.connection != null) {
            Minecraft.getInstance().player.connection.sendCommand("dm mob select " + id);
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(520, width - 24);
        int x = (width - panelWidth) / 2;
        graphics.fill(x, 30, x + panelWidth, height - 8, 0xE51B1B24);
        graphics.drawCenteredString(font, "Selecciona una criatura", width / 2, 36, 0xFFFFFFFF);
        graphics.drawString(font, "Incluye mobs de Minecraft y de todos los mods cargados.", x + 10, 77, 0xFFCCCCCC);
        List<ResourceLocation> filtered = filtered();
        int pages = Math.max(1, (filtered.size() + 19) / 20);
        graphics.drawString(font, filtered.size() + " resultados · página " + (page + 1) + "/" + pages,
                x + 100, height - 29, 0xFFCCCCCC);
        super.render(graphics, mouseX, mouseY, delta);
    }
}
