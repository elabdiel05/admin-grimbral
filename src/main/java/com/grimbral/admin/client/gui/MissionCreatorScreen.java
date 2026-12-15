package com.grimbral.admin.client.gui;

import com.grimbral.admin.network.GrimbralNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MissionCreatorScreen extends Screen {
    private String selectedType = "crear";
    private int amount = 10;
    private int hours = 12;
    private EditBox targetBox;

    public MissionCreatorScreen() {
        super(Component.literal("GESTOR DE MISIONES // GRIMBRAL"));
    }

    @Override
    protected void init() {
        super.init();
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 150;
        int top = cy - 95;

        addRenderableWidget(Button.builder(Component.literal(selectedType.equals("crear") ? "[CREAR]" : "CREAR"), b -> { selectedType = "crear"; rebuildWidgets(); }).bounds(left + 8, top + 32, 54, 18).build());
        addRenderableWidget(Button.builder(Component.literal(selectedType.equals("matar") ? "[MATAR]" : "MATAR"), b -> { selectedType = "matar"; rebuildWidgets(); }).bounds(left + 65, top + 32, 54, 18).build());
        addRenderableWidget(Button.builder(Component.literal(selectedType.equals("minar") ? "[MINAR]" : "MINAR"), b -> { selectedType = "minar"; rebuildWidgets(); }).bounds(left + 122, top + 32, 54, 18).build());
        addRenderableWidget(Button.builder(Component.literal(selectedType.equals("obtener") ? "[OBTENER]" : "OBTENER"), b -> { selectedType = "obtener"; rebuildWidgets(); }).bounds(left + 179, top + 32, 62, 18).build());
        addRenderableWidget(Button.builder(Component.literal("ACTIVAS"), b -> {
            ClientPlayNetworking.send(new GrimbralNetworking.MissionCreatePayload("open_active", "", 0, 0));
        }).bounds(left + 244, top + 32, 48, 18).build());

        String prevTarget = (targetBox != null) ? targetBox.getValue() : "diamond";
        targetBox = new EditBox(this.font, left + 14, top + 68, 272, 18, Component.literal("Objetivo ID"));
        targetBox.setValue(prevTarget);
        addRenderableWidget(targetBox);

        addRenderableWidget(Button.builder(Component.literal("-10"), b -> { amount = Math.max(1, amount - 10); rebuildWidgets(); }).bounds(left + 14, top + 104, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+10"), b -> { amount += 10; rebuildWidgets(); }).bounds(left + 114, top + 104, 34, 18).build());

        addRenderableWidget(Button.builder(Component.literal("-1h"), b -> { hours = Math.max(1, hours - 1); rebuildWidgets(); }).bounds(left + 162, top + 104, 34, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+1h"), b -> { hours += 1; rebuildWidgets(); }).bounds(left + 252, top + 104, 34, 18).build());

        addRenderableWidget(Button.builder(Component.literal("CONFIGURAR RECOMPENSA (COFRE) ➔"), b -> {
            String tgt = targetBox.getValue().trim().isEmpty() ? "diamond" : targetBox.getValue().trim();
            ClientPlayNetworking.send(new GrimbralNetworking.MissionCreatePayload(selectedType, tgt, amount, hours));
        }).bounds(left + 35, top + 136, 230, 20).build());

        addRenderableWidget(Button.builder(Component.literal("CERRAR"), b -> this.onClose()).bounds(cx - 45, top + 162, 90, 18).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 150;
        int top = cy - 95;

        g.fill(left, top, cx + 150, cy + 95, 0xEE0B101B);
        g.fill(left, top, cx + 150, top + 24, 0xFF1A1038);
        g.outline(left, top, 300, 190, 0xFF9D4EDD);

        g.text(this.font, "TERMINAL DE MISIONES // EVENTO", left + 10, top + 8, 0xFFE0AAFF, false);
        g.text(this.font, "ID del bloque, ítem o entidad:", left + 14, top + 56, 0xFFB0C4DE, false);
        g.centeredText(this.font, "Cant: " + amount, left + 81, top + 109, 0xFFFFD700);
        g.centeredText(this.font, hours + "h", left + 224, top + 109, 0xFF00E5FF);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}