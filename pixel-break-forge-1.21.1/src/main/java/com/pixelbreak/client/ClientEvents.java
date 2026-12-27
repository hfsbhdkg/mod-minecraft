package com.pixelbreak.client;

import com.pixelbreak.PixelBreakMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = PixelBreakMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEvents {
    private static boolean pixelatedThisFrame = false;

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientPixelState.reset();
        PixelRenderer.release();
    }

    @SubscribeEvent
    public static void onRenderTickPre(TickEvent.RenderTickEvent.Pre event) {
        pixelatedThisFrame = false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        // Pixelate here if in "world" mode OR if HUD is hidden (F1) so F1 cannot bypass pixelation
        if (!ClientPixelState.isFullScreenMode() || mc.options.hideGui) {
            if (!pixelatedThisFrame) {
                PixelRenderer.applyPixelation();
                pixelatedThisFrame = true;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderHud(CustomizeGuiOverlayEvent.Chat event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();

        // In "full" mode, flush HUD draws and pixelate the whole in-game screen (world + hand + HUD)
        // Pause menu and chat input render afterwards, so menus remain readable!
        if (ClientPixelState.isFullScreenMode() && !pixelatedThisFrame) {
            guiGraphics.flush();
            PixelRenderer.applyPixelation();
            pixelatedThisFrame = true;
        }

        if (!mc.options.hideGui && ClientPixelState.isShowHud() && ClientPixelState.getBlocksBroken() > 0) {
            renderStatusBadge(guiGraphics, mc);
        }
    }

    private static void renderStatusBadge(GuiGraphics g, Minecraft mc) {
        int w = ClientPixelState.getLastEffectiveWidth();
        int h = ClientPixelState.getLastEffectiveHeight();
        if (w <= 0 || h <= 0) {
            w = mc.getMainRenderTarget().width;
            h = mc.getMainRenderTarget().height;
        }

        String text = I18n.get("pixelbreak.hud.status", w, h, ClientPixelState.getBlocksBroken());
        Font font = mc.font;
        int screenW = g.guiWidth();
        int textW = font.width(text);
        int boxW = textW + 14;
        int boxH = 16;
        int x = (screenW - boxW) / 2;
        int y = 6;

        g.fill(x, y, x + boxW, y + boxH, 0xB8101012);
        g.renderOutline(x, y, boxW, boxH, 0xCCFFFFFF);
        g.drawCenteredString(font, text, screenW / 2, y + 4, 0xFFF2F2F2);
    }
}
