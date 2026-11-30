package com.example.lantunnel.gui;

import com.example.lantunnel.LanTunnelFabricClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class TunnelSettingsScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget hostField;
    private TextFieldWidget portField;
    private boolean autoCopy;

    public TunnelSettingsScreen(Screen parent) {
        super(Text.literal("Cấu hình Máy chủ Trung gian (Relay Server)"));
        this.parent = parent;
        this.autoCopy = LanTunnelFabricClient.config.autoCopyIpOnStart;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int startY = 70;

        // Ô nhập IP/Domain VPS trung gian
        this.hostField = new TextFieldWidget(this.textRenderer, centerX - 110, startY, 220, 20, Text.literal("Relay Host"));
        this.hostField.setMaxLength(128);
        this.hostField.setText(LanTunnelFabricClient.config.relayHost);
        this.addDrawableChild(this.hostField);

        // Ô nhập Port điều khiển
        this.portField = new TextFieldWidget(this.textRenderer, centerX - 110, startY + 42, 220, 20, Text.literal("Relay Port"));
        this.portField.setMaxLength(5);
        this.portField.setText(String.valueOf(LanTunnelFabricClient.config.relayPort));
        this.addDrawableChild(this.portField);

        // Nút bật/tắt tự động sao chép IP khi mở phòng
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Tự động Copy IP khi mở: " + (autoCopy ? "§aBẬT" : "§cTẮT")),
                btn -> {
                    autoCopy = !autoCopy;
                    btn.setMessage(Text.literal("Tự động Copy IP khi mở: " + (autoCopy ? "§aBẬT" : "§cTẮT")));
                }
        ).dimensions(centerX - 110, startY + 74, 220, 20).build());

        // Nút Lưu & Quay lại
        this.addDrawableChild(ButtonWidget.builder(Text.literal("§aLưu cấu hình"), btn -> {
            LanTunnelFabricClient.config.relayHost = this.hostField.getText().trim();
            try {
                int p = Integer.parseInt(this.portField.getText().trim());
                if (p > 0 && p <= 65535) LanTunnelFabricClient.config.relayPort = p;
            } catch (NumberFormatException ignored) {}
            LanTunnelFabricClient.config.autoCopyIpOnStart = autoCopy;
            LanTunnelFabricClient.config.save();
            if (this.client != null) this.client.setScreen(this.parent);
        }).dimensions(centerX - 110, startY + 110, 105, 20).build());

        // Nút Hủy
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Hủy"), btn -> {
            if (this.client != null) this.client.setScreen(this.parent);
        }).dimensions(centerX + 5, startY + 110, 105, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        int centerX = this.width / 2;

        // Khung nền bán trong suốt kiểu hiện đại
        context.fill(centerX - 130, 35, centerX + 130, 215, 0x90000000);
        context.drawBorder(centerX - 130, 35, 260, 180, 0xFF55FF55);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, centerX, 45, 0xFFFFFF);
        context.drawTextWithShadow(this.textRenderer, "Địa chỉ IP / Domain Server trung gian:", centerX - 110, 58, 0xAAAAAA);
        context.drawTextWithShadow(this.textRenderer, "Cổng kết nối (Control Port):", centerX - 110, 100, 0xAAAAAA);

        super.render(context, mouseX, mouseY, delta);
    }
}
