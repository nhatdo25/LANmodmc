package com.example.lantunnel.mixin;

import com.example.lantunnel.LanTunnelFabricClient;
import com.example.lantunnel.gui.TunnelSettingsScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.OpenToLanScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OpenToLanScreen.class)
public abstract class OpenToLanScreenMixin extends Screen {

    @Unique
    private TextFieldWidget lantunnel$passwordField;

    protected OpenToLanScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lantunnel$initCustomUi(CallbackInfo ci) {
        int centerX = this.width / 2;
        int panelY = this.height - 84;

        // Nút bật/tắt Chơi Crack kèm Tooltip giải thích
        ButtonWidget crackBtn = ButtonWidget.builder(
                lantunnel$getCrackLabel(),
                btn -> {
                    LanTunnelFabricClient.allowCrackedPlayers = !LanTunnelFabricClient.allowCrackedPlayers;
                    btn.setMessage(lantunnel$getCrackLabel());
                }
        ).dimensions(centerX - 150, panelY + 18, 135, 20)
         .tooltip(Tooltip.of(Text.literal("BẬT: Cho phép người chơi dùng Launcher Crack (TLauncher, SKlauncher...) vào phòng mà không bị lỗi Invalid Session.")))
         .build();
        this.addDrawableChild(crackBtn);

        // Ô nhập Mật khẩu phòng
        this.lantunnel$passwordField = new TextFieldWidget(
                this.textRenderer,
                centerX - 10,
                panelY + 18,
                135,
                20,
                Text.literal("Mật khẩu")
        );
        this.lantunnel$passwordField.setPlaceholder(Text.literal("§7Mật khẩu (Tùy chọn)"));
        this.lantunnel$passwordField.setChangedListener(val -> LanTunnelFabricClient.roomPassword = val.trim());
        this.addDrawableChild(this.lantunnel$passwordField);

        // Nút bánh răng ⚙ mở cấu hình Relay Server
        ButtonWidget gearBtn = ButtonWidget.builder(
                Text.literal("⚙"),
                btn -> {
                    if (this.client != null) {
                        this.client.setScreen(new TunnelSettingsScreen(this));
                    }
                }
        ).dimensions(centerX + 130, panelY + 18, 20, 20)
         .tooltip(Tooltip.of(Text.literal("Cấu hình IP/Port của máy chủ trung gian")))
         .build();
        this.addDrawableChild(gearBtn);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void lantunnel$renderCard(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        int centerX = this.width / 2;
        int panelY = this.height - 84;

        // Thẻ Card hiện đại bao quanh khu vực LAN Tunnel
        context.fill(centerX - 155, panelY, centerX + 155, panelY + 44, 0x65000000);
        context.drawBorder(centerX - 155, panelY, 310, 44, 0x8055FF55);

        String header = "§b⚡ LAN Tunnel Relay §8| §7Server: §f" + LanTunnelFabricClient.config.relayHost;
        context.drawTextWithShadow(this.textRenderer, header, centerX - 150, panelY + 5, 0xFFFFFF);
    }

    @Unique
    private Text lantunnel$getCrackLabel() {
        return Text.literal("Chơi Crack: " + (LanTunnelFabricClient.allowCrackedPlayers ? "§aBẬT" : "§cTẮT"));
    }
}
