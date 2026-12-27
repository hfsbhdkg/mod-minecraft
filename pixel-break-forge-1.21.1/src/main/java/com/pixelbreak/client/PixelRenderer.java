package com.pixelbreak.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public class PixelRenderer {
    private static TextureTarget lowResTarget = null;
    private static int cachedTargetW = -1;
    private static int cachedTargetH = -1;

    public static void applyPixelation() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) {
            return;
        }

        int mainW = mainTarget.width;
        int mainH = mainTarget.height;
        if (mainW <= 1 || mainH <= 1) {
            return;
        }

        int targetW = ClientPixelState.computeTargetWidth(mainW);
        int targetH = ClientPixelState.computeTargetHeight(mainH);
        ClientPixelState.setLastEffectiveResolution(targetW, targetH);

        if (targetW >= mainW && targetH >= mainH) {
            return;
        }

        // Save OpenGL state so vanilla rendering is completely unaffected
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        try {
            ensureTarget(targetW, targetH);
            if (lowResTarget == null) {
                return;
            }

            if (scissorEnabled) {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }

            // 1. Downscale main framebuffer -> lowResTarget
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainTarget.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, mainW, mainH,
                    0, 0, targetW, targetH,
                    GL11.GL_COLOR_BUFFER_BIT,
                    GL11.GL_LINEAR
            );

            // 2. Upscale lowResTarget -> main framebuffer using GL_NEAREST for crisp large pixels
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lowResTarget.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mainTarget.frameBufferId);
            GL30.glBlitFramebuffer(
                    0, 0, targetW, targetH,
                    0, 0, mainW, mainH,
                    GL11.GL_COLOR_BUFFER_BIT,
                    GL11.GL_NEAREST
            );
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
            GL11.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
            if (scissorEnabled) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    private static void ensureTarget(int width, int height) {
        if (lowResTarget == null) {
            lowResTarget = new TextureTarget(width, height, false, Minecraft.ON_OSX);
            lowResTarget.setFilterMode(GL11.GL_NEAREST);
            cachedTargetW = width;
            cachedTargetH = height;
        } else if (cachedTargetW != width || cachedTargetH != height) {
            lowResTarget.resize(width, height, Minecraft.ON_OSX);
            lowResTarget.setFilterMode(GL11.GL_NEAREST);
            cachedTargetW = width;
            cachedTargetH = height;
        }
    }

    public static void release() {
        if (lowResTarget != null) {
            lowResTarget.destroyBuffers();
            lowResTarget = null;
        }
        cachedTargetW = -1;
        cachedTargetH = -1;
    }
}
