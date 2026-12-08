package com.example.lantunnel.mixin;

import com.example.lantunnel.LanTunnelNeoForge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    @Unique
    private Button lantunnel$copyPortBtn;

    @Unique
    private long lantunnel$copiedTime = 0;

    protected PauseScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "createPauseMenu", at = @At("TAIL"))
    private void lantunnel$addCopyPortButton(CallbackInfo ci) {
        if (!LanTunnelNeoForge.isLanPublished || LanTunnelNeoForge.currentLanPort <= 0) return;

        lantunnel$copyPortBtn = Button.builder(
                Component.literal("📋 Copy Port LAN"),
                btn -> {
                    if (this.minecraft != null) {
                        this.minecraft.keyboardHandler.setClipboard(String.valueOf(LanTunnelNeoForge.currentLanPort));
                        lantunnel$copiedTime = System.currentTimeMillis();
                        btn.setMessage(Component.literal("§a✔ Đã Copy Port!"));
                    }
                }
        ).bounds(this.width - 125, 10, 115, 20)
         .tooltip(Tooltip.create(Component.literal("Sao chép nhanh cổng LAN để dán vào Local Port trên Playit.gg")))
         .build();

        this.addRenderableWidget(lantunnel$copyPortBtn);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void lantunnel$renderStatusBadge(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!LanTunnelNeoForge.isLanPublished || LanTunnelNeoForge.currentLanPort <= 0) return;

        if (lantunnel$copyPortBtn != null && lantunnel$copiedTime > 0
                && System.currentTimeMillis() - lantunnel$copiedTime > 2000) {
            lantunnel$copyPortBtn.setMessage(Component.literal("📋 Copy Port LAN"));
            lantunnel$copiedTime = 0;
        }

        int boxWidth = 205;
        graphics.fill(8, 8, 8 + boxWidth, 44, 0x85000000);
        graphics.renderOutline(8, 8, boxWidth, 36, 0xFF55FF55);

        String crackStatus = LanTunnelNeoForge.allowCrackedPlayers ? "§aCrack: BẬT" : "§cCrack: TẮT";
        graphics.drawString(this.font, "§a● Đang mở LAN §8| " + crackStatus, 14, 13, 0xFFFFFF);
        graphics.drawString(this.font, "§7Local Port (Playit): §e" + LanTunnelNeoForge.currentLanPort, 14, 27, 0xFFFFFF);
    }
}
