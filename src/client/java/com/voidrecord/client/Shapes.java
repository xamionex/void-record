package com.voidrecord.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.voidrecord.audio.Pcm;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Any number of coloured boxes that count as a single GUI element. The GUI compares every new element
 * with all earlier ones, so drawing each line of a sound wave on its own would be slow.
 */
final class Shapes implements GuiElementRenderState {
    private final IntArrayList boxes = new IntArrayList();
    private final Matrix3x2f pose;
    private final ScreenRectangle bounds;

    private Shapes(Matrix3x2f pose, ScreenRectangle bounds) {
        this.pose = pose;
        this.bounds = bounds;
    }

    /** Boxes can be added until the frame is finished. They're all below whatever is drawn after this call. */
    static Shapes start(GuiGraphicsExtractor ctx) {
        Shapes shapes = new Shapes(new Matrix3x2f(ctx.pose()), new ScreenRectangle(0, 0, ctx.guiWidth(), ctx.guiHeight()));
        ctx.guiRenderState.addGuiElement(shapes);
        return shapes;
    }

    void fill(int x0, int y0, int x1, int y1, int color) {
        if (x1 <= x0 || y1 <= y0) return;
        boxes.add(x0);
        boxes.add(y0);
        boxes.add(x1);
        boxes.add(y1);
        boxes.add(color);
    }

    /** The loudest point of every column of pixels. */
    static float[] columns(Pcm pcm, int width) {
        float[] out = new float[Math.max(1, width)], s = pcm.samples();
        for (int x = 0; x < out.length; x++) {
            int end = (int) ((x + 1L) * s.length / out.length);
            for (int i = (int) ((long) x * s.length / out.length); i < end; i++) out[x] = Math.max(out[x], Math.abs(s[i]));
        }
        return out;
    }

    /** @param highlight columns before this are brighter, because they were played already */
    void wave(float[] columns, float scale, int x, int middle, int height, int color, int bright, int highlight) {
        for (int i = 0; i < columns.length; i++) {
            int half = Math.round(Math.min(1, columns[i] * scale) * height / 2f);
            fill(x + i, middle - half, x + i + 1, middle + half + 1, i < highlight ? bright : color);
        }
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        for (int i = 0; i < boxes.size(); i += 5) {
            int x0 = boxes.getInt(i), y0 = boxes.getInt(i + 1), x1 = boxes.getInt(i + 2), y1 = boxes.getInt(i + 3), color = boxes.getInt(i + 4);
            vc.addVertexWith2DPose(pose, x0, y0).setColor(color);
            vc.addVertexWith2DPose(pose, x0, y1).setColor(color);
            vc.addVertexWith2DPose(pose, x1, y1).setColor(color);
            vc.addVertexWith2DPose(pose, x1, y0).setColor(color);
        }
    }

    @Override public GuiPipeline pipeline() { return GuiPipeline.DEFAULT; }
    @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
    @Override public @Nullable ScreenRectangle scissorArea() { return null; }
    @Override public ScreenRectangle bounds() { return bounds; }
}
