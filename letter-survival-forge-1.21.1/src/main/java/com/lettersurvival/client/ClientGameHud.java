package com.lettersurvival.client;

import com.lettersurvival.game.GameManager;
import com.lettersurvival.game.GamePhase;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

public class ClientGameHud {
    private static final float MOVE_UP_ANIMATION_MS = 550.0F;

    public static void render(GuiGraphics guiGraphics) {
        GamePhase phase = ClientGameState.getPhase();
        if (phase == GamePhase.IDLE) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int screenW = guiGraphics.guiWidth();
        int screenH = guiGraphics.guiHeight();

        RenderSystem.enableBlend();
        guiGraphics.pose().pushPose();

        switch (phase) {
            case WAITING -> renderWaitingBadge(guiGraphics, font, screenW);
            case SPINNING -> renderSpinningRoulette(guiGraphics, font, screenW, screenH);
            case REVEAL_PAUSE -> renderRevealCenter(guiGraphics, font, screenW, screenH);
            case SEARCHING -> renderSearchingPhase(guiGraphics, font, screenW, screenH);
            case VANISHED -> renderVanishedPhase(guiGraphics, font, screenW);
            default -> {}
        }

        guiGraphics.pose().popPose();
        RenderSystem.disableBlend();
    }

    private static void renderWaitingBadge(GuiGraphics g, Font font, int screenW) {
        int seconds = Math.max(1, (int) Math.ceil(ClientGameState.getRemainingSeconds()));
        String text = I18n.get("lettersurvival.hud.next_round", seconds);
        int textW = font.width(text);
        int boxW = textW + 18;
        int boxH = 18;
        int x = (screenW - boxW) / 2;
        int y = 8;

        g.fill(x, y, x + boxW, y + boxH, 0xAA10141C);
        g.renderOutline(x, y, boxW, boxH, 0xCC4A90E2);
        g.drawCenteredString(font, text, screenW / 2, y + 5, 0xFFE6F0FF);
    }

    private static void renderSpinningRoulette(GuiGraphics g, Font font, int screenW, int screenH) {
        float progress = ClientGameState.getPhaseProgress();
        // Smooth deceleration curve (fast spin -> slow stop right on targetLetter)
        float eased = 1.0F - (float) Math.pow(1.0F - progress, 3.2F);

        String alphabet = ClientGameState.getAlphabet();
        if (alphabet.isEmpty()) {
            alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        }
        char target = ClientGameState.getTargetLetter();
        int targetIdx = alphabet.indexOf(target);
        if (targetIdx < 0) {
            targetIdx = 0;
        }

        int totalSteps = 34;
        // Pick deterministic starting offset so final step lands squarely on targetIdx
        int startIdx = Math.floorMod(targetIdx - totalSteps, alphabet.length());
        float floatStep = eased * totalSteps;
        int currentStep = (int) Math.floor(floatStep);
        float subOffset = floatStep - currentStep;

        ClientGameState.notifySpinStep(currentStep);

        int centerX = screenW / 2;
        int centerY = screenH / 2 - 12;

        int boxW = 86;
        int boxH = 74;
        int bx = centerX - boxW / 2;
        int by = centerY - boxH / 2;

        // Label above card
        String header = I18n.get("lettersurvival.hud.spinning");
        g.drawCenteredString(font, header, centerX, by - 14, 0xFFFFD766);

        // Card background & golden frame
        g.fill(bx, by, bx + boxW, by + boxH, 0xDD11131A);
        g.renderOutline(bx, by, boxW, boxH, 0xFFFFC107);
        g.renderOutline(bx + 2, by + 2, boxW - 4, boxH - 4, 0x66FFD54F);

        // Scissor clip inside box for vertical slot-machine reel
        g.enableScissor(bx + 3, by + 3, bx + boxW - 3, by + boxH - 3);

        int slotSpacing = 44;
        for (int offset = -1; offset <= 1; offset++) {
            int idx = Math.floorMod(startIdx + currentStep + offset, alphabet.length());
            char letter = (currentStep + offset == totalSteps) ? target : alphabet.charAt(idx);
            float yPos = centerY + (offset - subOffset) * slotSpacing;

            float distFromCenter = Math.abs(yPos - centerY) / (float) slotSpacing;
            int alpha = (int) (Math.max(0.15F, 1.0F - distFromCenter * 0.8F) * 255.0F);
            int color = (alpha << 24) | (offset == 0 && subOffset < 0.5F ? 0xFFFFFF : 0xA0B0C8);

            drawScaledCenteredLetter(g, font, String.valueOf(letter), centerX, yPos, 4.2F, color);
        }

        g.disableScissor();

        // Center pointer triangles / markers on left & right
        g.fill(bx - 5, centerY - 2, bx + 3, centerY + 2, 0xFFFFC107);
        g.fill(bx + boxW - 3, centerY - 2, bx + boxW + 5, centerY + 2, 0xFFFFC107);
    }

    private static void renderRevealCenter(GuiGraphics g, Font font, int screenW, int screenH) {
        float progress = ClientGameState.getPhaseProgress();
        // Punchy pop-in bounce
        float popScale;
        if (progress < 0.25F) {
            float t = progress / 0.25F;
            popScale = 1.0F + 0.25F * (float) Math.sin(t * Math.PI);
        } else {
            popScale = 1.0F;
        }

        int centerX = screenW / 2;
        int centerY = screenH / 2 - 12;

        drawLetterCard(g, font, centerX, centerY, 4.4F * popScale, 88, 76, 0xFFFFD54F, 0xEE181A24, 0xFFFFFFFF);
    }

    private static void renderSearchingPhase(GuiGraphics g, Font font, int screenW, int screenH) {
        float elapsedMs = ClientGameState.getPhaseElapsedMillis();
        float moveT = Math.min(1.0F, elapsedMs / MOVE_UP_ANIMATION_MS);
        // Smooth ease-in-out cubic transition from center to top
        float easedMove = moveT < 0.5F
                ? 4.0F * moveT * moveT * moveT
                : 1.0F - (float) Math.pow(-2.0F * moveT + 2.0F, 3.0F) / 2.0F;

        float startX = screenW / 2.0F;
        float startY = screenH / 2.0F - 12.0F;
        float endY = 30.0F;

        float curY = lerp(startY, endY, easedMove);
        float letterScale = lerp(4.4F, 2.4F, easedMove);
        int boxW = (int) lerp(88.0F, 48.0F, easedMove);
        int boxH = (int) lerp(76.0F, 38.0F, easedMove);

        float remainingSec = ClientGameState.getRemainingSeconds();
        boolean urgent = remainingSec <= 3.0F;
        int borderColor = urgent ? 0xFFFF4444 : (remainingSec <= 5.0F ? 0xFFFFB300 : 0xFF42E395);

        drawLetterCard(g, font, startX, curY, letterScale, boxW, boxH, borderColor, 0xDD111622, 0xFFFFFFFF);

        // Once mostly moved up, display timer bar & standing block helper
        if (moveT > 0.6F) {
            float alphaFactor = Math.min(1.0F, (moveT - 0.6F) / 0.4F);
            int alphaByte = (int) (alphaFactor * 255.0F) << 24;

            int barW = 140;
            int barH = 7;
            int barX = (screenW - barW) / 2;
            int barY = (int) endY + 24;

            float ratio = Math.max(0.0F, Math.min(1.0F, remainingSec / 10.0F));
            int fillW = (int) (barW * ratio);

            g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xAA000000);
            g.fill(barX, barY, barX + fillW, barY + barH, borderColor);

            String timerStr = String.format(Locale.ROOT, "%.1fс", remainingSec);
            String label = I18n.get("lettersurvival.hud.find_block") + " " + timerStr;
            g.drawCenteredString(font, label, screenW / 2, barY + 10, alphaByte | (urgent ? 0xFF6666 : 0xFFFFFF));

            renderStandingBlockStatus(g, font, screenW / 2, barY + 22);
        }
    }

    private static void renderVanishedPhase(GuiGraphics g, Font font, int screenW) {
        float remainingSec = ClientGameState.getRemainingSeconds();
        int centerX = screenW / 2;
        int cardY = 30;

        int pulseColor = ((System.currentTimeMillis() / 250L) % 2L == 0L) ? 0xFFFF3B5C : 0xFFD926A9;
        drawLetterCard(g, font, centerX, cardY, 2.4F, 48, 38, pulseColor, 0xDD240E1A, 0xFFFFE6EE);

        int barW = 150;
        int barH = 7;
        int barX = (screenW - barW) / 2;
        int barY = cardY + 24;

        float ratio = Math.max(0.0F, Math.min(1.0F, remainingSec / 10.0F));
        int fillW = (int) (barW * ratio);

        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xAA000000);
        g.fill(barX, barY, barX + fillW, barY + barH, pulseColor);

        String secText = String.format(Locale.ROOT, "%.1f", remainingSec);
        String label = I18n.get("lettersurvival.hud.vanished", secText);
        g.drawCenteredString(font, label, centerX, barY + 10, 0xFFFFB8CC);

        renderStandingBlockStatus(g, font, centerX, barY + 22);
    }

    private static void renderStandingBlockStatus(GuiGraphics g, Font font, int centerX, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        BlockPos belowPos = BlockPos.containing(mc.player.getX(), mc.player.getY() - 0.15, mc.player.getZ());
        BlockState state = mc.level.getBlockState(belowPos);
        if (state.isAir()) {
            // Also check the block the player is inside (e.g. water, ladder, carpet)
            state = mc.level.getBlockState(mc.player.blockPosition());
        }

        if (state.isAir()) {
            String msg = I18n.get("lettersurvival.hud.standing_air");
            g.drawCenteredString(font, msg, centerX, y, 0xFFFF7070);
            return;
        }

        Block block = state.getBlock();
        String blockName = I18n.get(block.getDescriptionId());
        char firstLetter = GameManager.extractFirstLetter(blockName);
        char target = GameManager.normalizeLetter(ClientGameState.getTargetLetter());
        boolean matches = (firstLetter != 0 && firstLetter == target);

        String msg = matches
                ? I18n.get("lettersurvival.hud.standing_ok", blockName)
                : I18n.get("lettersurvival.hud.standing_bad", blockName);
        int color = matches ? 0xFF55FF88 : 0xFFFF6666;
        g.drawCenteredString(font, msg, centerX, y, color);
    }

    private static void drawLetterCard(
            GuiGraphics g,
            Font font,
            float centerX,
            float centerY,
            float letterScale,
            int boxW,
            int boxH,
            int borderColor,
            int bgColor,
            int textColor
    ) {
        int bx = Math.round(centerX - boxW / 2.0F);
        int by = Math.round(centerY - boxH / 2.0F);

        g.fill(bx, by, bx + boxW, by + boxH, bgColor);
        g.renderOutline(bx, by, boxW, boxH, borderColor);

        String letter = String.valueOf(ClientGameState.getTargetLetter());
        drawScaledCenteredLetter(g, font, letter, centerX, centerY, letterScale, textColor);
    }

    private static void drawScaledCenteredLetter(
            GuiGraphics g,
            Font font,
            String letter,
            float centerX,
            float centerY,
            float scale,
            int color
    ) {
        g.pose().pushPose();
        g.pose().translate(centerX, centerY, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        int w = font.width(letter);
        g.drawString(font, letter, Math.round(-w / 2.0F), Math.round(-font.lineHeight / 2.0F) + 1, color, true);
        g.pose().popPose();
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
