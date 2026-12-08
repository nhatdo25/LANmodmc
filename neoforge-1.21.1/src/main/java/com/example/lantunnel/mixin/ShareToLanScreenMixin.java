package com.example.lantunnel.mixin;

import com.example.lantunnel.LanTunnelNeoForge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShareToLanScreen.class)
public abstract class ShareToLanScreenMixin extends Screen {
    protected ShareToLanScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lantunnel$initUi(CallbackInfo ci) {
        int centerX = this.width / 2;
        int panelY = 128;

        Button crackBtn = Button.builder(
                lantunnel$getCrackLabel(),
                btn -> {
                    LanTunnelNeoForge.allowCrackedPlayers = !LanTunnelNeoForge.allowCrackedPlayers;
                    btn.setMessage(lantunnel$getCrackLabel());
                }
        ).bounds(centerX - 150, panelY + 18, 300, 20)
         .tooltip(Tooltip.create(Component.literal(
                 "BẬT: Cho phép người chơi dùng Launcher Crack vào phòng mà không bị lỗi Invalid Session.")))
         .build();

        this.addRenderableWidget(crackBtn);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void lantunnel$renderCard(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        int centerX = this.width / 2;
        int panelY = 128;

        graphics.fill(centerX - 155, panelY, centerX + 155, panelY + 44, 0x65000000);
        graphics.renderOutline(centerX - 155, panelY, 310, 44, 0x8055FF55);
        graphics.drawString(this.font,
                "§b⚡ LAN Tunnel (Playit.gg) §8| §7Tự động Copy Port khi mở",
                centerX - 150, panelY + 5, 0xFFFFFF);
    }

    @Unique
    private Component lantunnel$getCrackLabel() {
        return Component.literal("Chế độ chơi Crack (Offline Mode): "
                + (LanTunnelNeoForge.allowCrackedPlayers ? "§aBẬT" : "§cTẮT"));
    }
}
