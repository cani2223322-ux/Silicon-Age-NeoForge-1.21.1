package com.sc.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Responsive container screen base for wide/tall Silicon Age consoles (444x266, 316x264, 316x252).
 * When the logical viewport fits the console, uiScale stays 1.0 (pure vanilla passthrough).
 * At small window sizes or high guiScale (e.g. 427x240), scales uniformly down to [0.5, 1.0]
 * so titles, tabs, slots, and player hotbar stay completely visible and accurately clickable.
 */
public abstract class ScaledContainerScreenSC<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {

    private float uiScale = 1.0F;
    private int logicalW;
    private int logicalH;

    protected ScaledContainerScreenSC(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        recomputeViewportScale();
    }

    private void recomputeViewportScale() {
        if (width >= imageWidth + 4 && height >= imageHeight + 4) {
            uiScale = 1.0F;
            logicalW = width;
            logicalH = height;
            return;
        }
        uiScale = Math.clamp(Math.min((width - 4.0F) / Math.max(1, imageWidth),
                (height - 4.0F) / Math.max(1, imageHeight)), 0.5F, 1.0F);
        logicalW = Math.max(imageWidth + 4, Math.round(width / uiScale));
        logicalH = Math.max(imageHeight + 4, Math.round(height / uiScale));
        leftPos = Math.round((logicalW - imageWidth) / 2.0F);
        topPos = Math.round((logicalH - imageHeight) / 2.0F);
    }

    protected float getUiScale() {
        return uiScale;
    }

    protected double toLogicalX(double mouseX) {
        return uiScale < 0.999F ? mouseX / uiScale : mouseX;
    }

    protected double toLogicalY(double mouseY) {
        return uiScale < 0.999F ? mouseY / uiScale : mouseY;
    }

    protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (uiScale >= 0.999F) {
            renderScaled(g, mouseX, mouseY, partialTick);
            return;
        }
        int realW = this.width;
        int realH = this.height;
        int lmx = (int) Math.round(mouseX / uiScale);
        int lmy = (int) Math.round(mouseY / uiScale);
        this.width = logicalW;
        this.height = logicalH;
        g.pose().pushPose();
        g.pose().scale(uiScale, uiScale, 1.0F);
        try {
            renderScaled(g, lmx, lmy, partialTick);
        } finally {
            g.pose().popPose();
            this.width = realW;
            this.height = realH;
        }
    }

    protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    protected boolean onScaledMouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX, mouseY, button);
    }

    protected boolean onScaledMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    protected boolean onScaledMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return onScaledMouseClicked(toLogicalX(mouseX), toLogicalY(mouseY), button);
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        return onScaledMouseReleased(toLogicalX(mouseX), toLogicalY(mouseY), button);
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return onScaledMouseDragged(toLogicalX(mouseX), toLogicalY(mouseY), button,
                toLogicalX(dragX), toLogicalY(dragY));
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return onScaledMouseScrolled(toLogicalX(mouseX), toLogicalY(mouseY), scrollX, scrollY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(toLogicalX(mouseX), toLogicalY(mouseY));
    }
}
