package com.example.lantunnel.mixin;

import com.example.lantunnel.LanTunnelFabricClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {

    @Unique
    private ButtonWidget lantunnel$copyIpBtn;

    @Unique
    private long lantunnel$copiedTime = 0;

    protected GameMenuScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void lantunnel$addStatusWidget(CallbackInfo ci) {
        if (LanTunnelFabricClient.currentState == LanTunnelFabricClient.TunnelState.OFFLINE) return;

        // Nút Copy IP nhanh ngay trong Menu ESC (giống Essential / e4mc)
        this.lantunnel$copyIpBtn = ButtonWidget.builder(
                Text.literal("📋 Copy IP Phòng"),
                btn -> {
                    if (this.client != null && !LanTunnelFabricClient.publicAddress.isEmpty()) {
                        this.client.keyboard.setClipboard(LanTunnelFabricClient.publicAddress);
                        this.lantunnel$copiedTime = System.currentTimeMillis();
                        btn.setMessage(Text.literal("§a✔ Đã Copy IP!"));
                    }
                }
        ).dimensions(this.width - 125, 10, 115, 20)
         .tooltip(Tooltip.of(Text.literal("Nhấn để sao chép địa chỉ IP phòng gửi cho bạn bè")))
         .build();

        this.addDrawableChild(this.lantunnel$copyIpBtn);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void lantunnel$renderStatusBadge(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (LanTunnelFabricClient.currentState == LanTunnelFabricClient.TunnelState.OFFLINE) return;

        // Reset chữ nút Copy sau 2 giây
        if (this.lantunnel$copyIpBtn != null && this.lantunnel$copiedTime > 0
                && System.currentTimeMillis() - this.lantunnel$copiedTime > 2000) {
            this.lantunnel$copyIpBtn.setMessage(Text.literal("📋 Copy IP Phòng"));
            this.lantunnel$copiedTime = 0;
        }

        // Badge hiển thị trạng thái kết nối & IP góc trên bên trái màn hình ESC
        int boxWidth = 210;
        context.fill(8, 8, 8 + boxWidth, 44, 0x85000000);
        context.drawBorder(8, 8, boxWidth, 36, 0xFF44AAFF);

        context.drawTextWithShadow(this.textRenderer, LanTunnelFabricClient.currentState.display, 14, 13, 0xFFFFFF);
        String ipLine = LanTunnelFabricClient.publicAddress.isEmpty()
                ? "§7Đang cấp phát địa chỉ..."
                : "§e" + LanTunnelFabricClient.publicAddress;
        context.drawTextWithShadow(this.textRenderer, ipLine, 14, 27, 0xFFFFFF);
    }
}
