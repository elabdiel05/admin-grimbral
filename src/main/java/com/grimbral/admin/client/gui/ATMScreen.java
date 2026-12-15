package com.grimbral.admin.client.gui;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.client.AdminGrimbralClient;
import com.grimbral.admin.network.GrimbralNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class ATMScreen extends Screen {
    private int tab = 0; // 0=Ingresar, 1=Retirar, 2=Convertir, 3=Transferir
    private String selectedCurrency = "gold";
    private EditBox amountBox;
    private EditBox playerBox;

    public ATMScreen() {
        super(Component.literal("BANCO GRIMBRAL // TERMINAL ATM"));
    }

    @Override
    protected void init() {
        super.init();
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 150;
        int top = cy - 95;

        // Pestañas superiores
        addRenderableWidget(Button.builder(Component.literal("INGRESAR"), b -> { tab = 0; rebuildWidgets(); }).bounds(left + 8, top + 34, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("RETIRAR"), b -> { tab = 1; rebuildWidgets(); }).bounds(left + 80, top + 34, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("CONVERTIR"), b -> { tab = 2; rebuildWidgets(); }).bounds(left + 152, top + 34, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("TRANSFERIR"), b -> { tab = 3; rebuildWidgets(); }).bounds(left + 224, top + 34, 68, 18).build());

        if (tab == 0) {
            addRenderableWidget(Button.builder(Component.literal("+1 Dorada"), b -> sendBank("deposit", "gold", 1, "")).bounds(left + 14, top + 72, 86, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Todo Doradas"), b -> sendBank("deposit", "gold", 6400, "")).bounds(left + 14, top + 96, 86, 20).build());

            addRenderableWidget(Button.builder(Component.literal("+1 Morada"), b -> sendBank("deposit", "purple", 1, "")).bounds(left + 107, top + 72, 86, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Todo Moradas"), b -> sendBank("deposit", "purple", 6400, "")).bounds(left + 107, top + 96, 86, 20).build());

            addRenderableWidget(Button.builder(Component.literal("+1 Negra"), b -> sendBank("deposit", "black", 1, "")).bounds(left + 200, top + 72, 86, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Todo Negras"), b -> sendBank("deposit", "black", 6400, "")).bounds(left + 200, top + 96, 86, 20).build());
        } else if (tab == 1) {
            addCurrencySelectors(left, top + 64);
            amountBox = new EditBox(this.font, left + 14, top + 96, 130, 20, Component.literal("Cantidad"));
            amountBox.setValue("1");
            addRenderableWidget(amountBox);

            addRenderableWidget(Button.builder(Component.literal("RETIRAR MONEDAS"), b -> {
                int amt = parseAmount();
                if (amt > 0) sendBank("withdraw", selectedCurrency, amt, "");
            }).bounds(left + 152, top + 96, 134, 20).build());
        } else if (tab == 2) {
            addRenderableWidget(Button.builder(Component.literal("100 Doradas ➔ 1 Morada"), b -> sendBank("convert", "g_to_p", 1, "")).bounds(left + 14, top + 62, 132, 20).build());
            addRenderableWidget(Button.builder(Component.literal("1 Morada ➔ 100 Doradas"), b -> sendBank("convert", "p_to_g", 1, "")).bounds(left + 154, top + 62, 132, 20).build());
            addRenderableWidget(Button.builder(Component.literal("100 Moradas ➔ 1 Negra"), b -> sendBank("convert", "p_to_b", 1, "")).bounds(left + 14, top + 86, 132, 20).build());
            addRenderableWidget(Button.builder(Component.literal("1 Negra ➔ 10 Moradas"), b -> sendBank("convert", "b_to_p", 1, "")).bounds(left + 154, top + 86, 132, 20).build());
            addRenderableWidget(Button.builder(Component.literal("1 Negra ➔ 1000 Doradas"), b -> sendBank("convert", "b_to_g", 1, "")).bounds(left + 74, top + 110, 152, 20).build());
        } else if (tab == 3) {
            addCurrencySelectors(left, top + 60);
            playerBox = new EditBox(this.font, left + 14, top + 88, 130, 18, Component.literal("Jugador"));
            playerBox.setHint(Component.literal("Nombre jugador..."));
            addRenderableWidget(playerBox);

            amountBox = new EditBox(this.font, left + 152, top + 88, 60, 18, Component.literal("Cant."));
            amountBox.setValue("10");
            addRenderableWidget(amountBox);

            addRenderableWidget(Button.builder(Component.literal("ENVIAR"), b -> {
                int amt = parseAmount();
                String target = playerBox.getValue().trim();
                if (amt > 0 && !target.isEmpty()) sendBank("transfer", selectedCurrency, amt, target);
            }).bounds(left + 218, top + 88, 68, 18).build());
        }

        addRenderableWidget(Button.builder(Component.literal("CERRAR TERMINAL"), b -> this.onClose()).bounds(cx - 60, top + 162, 120, 18).build());
    }

    private void addCurrencySelectors(int left, int y) {
        addRenderableWidget(Button.builder(Component.literal(selectedCurrency.equals("gold") ? "[DORADA]" : "Dorada"), b -> { selectedCurrency = "gold"; rebuildWidgets(); }).bounds(left + 14, y, 86, 18).build());
        addRenderableWidget(Button.builder(Component.literal(selectedCurrency.equals("purple") ? "[MORADA]" : "Morada"), b -> { selectedCurrency = "purple"; rebuildWidgets(); }).bounds(left + 107, y, 86, 18).build());
        addRenderableWidget(Button.builder(Component.literal(selectedCurrency.equals("black") ? "[NEGRA]" : "Negra"), b -> { selectedCurrency = "black"; rebuildWidgets(); }).bounds(left + 200, y, 86, 18).build());
    }

    private int parseAmount() {
        try { return Math.max(1, Integer.parseInt(amountBox.getValue().trim())); }
        catch (Exception e) { return 1; }
    }

    private void sendBank(String action, String currency, int amount, String target) {
        ClientPlayNetworking.send(new GrimbralNetworking.BankActionPayload(action, currency, amount, target));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 150;
        int top = cy - 95;
        int right = cx + 150;
        int bottom = cy + 95;

        // Fondo panel tecnológico oscuro con borde neón cian
        g.fill(left, top, right, bottom, 0xEE0B101B);
        g.fill(left, top, right, top + 26, 0xFF102438);
        g.renderOutline(left, top, 300, 190, 0xFF00E5FF);

        // Título y saldo con iconos reales de monedas
        g.drawString(this.font, "BANCO GRIMBRAL // ATM", left + 10, top + 9, 0xFF00E5FF, false);

        g.renderItem(new ItemStack(AdminGrimbralMod.KI_BLACK), right - 145, top + 5);
        g.drawString(this.font, String.valueOf(AdminGrimbralClient.bankBlack), right - 127, top + 9, 0xFFFFFFFF, false);

        g.renderItem(new ItemStack(AdminGrimbralMod.KI_PURPLE), right - 98, top + 5);
        g.drawString(this.font, String.valueOf(AdminGrimbralClient.bankPurple), right - 80, top + 9, 0xFFE066FF, false);

        g.renderItem(new ItemStack(AdminGrimbralMod.KI_GOLD), right - 52, top + 5);
        g.drawString(this.font, String.valueOf(AdminGrimbralClient.bankGold), right - 34, top + 9, 0xFFFFD700, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}