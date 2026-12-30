package com.voidrecord.client;

import com.voidrecord.audio.Effect;
import com.voidrecord.audio.Effects;
import com.voidrecord.client.style.Styles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** The effects of a recording with their settings, and buttons to add and delete them. Adding one shows all kinds in place of the list. */
final class EffectsPanel {
    static final int WIDTH = 148;
    /** What the recorder has to leave free on its right side. */
    static final int SPACE = WIDTH + 12;
    private static final int SLIDER = 17, TITLE = 13, BUTTON = 18;

    private final List<Effect> effects = new ArrayList<>();
    private final Consumer<List<Effect>> change;
    private int selected = -1;
    private boolean picking, enabled = true;
    private double scroll;
    private Button newButton, deleteButton;
    private Rows rows;

    EffectsPanel(List<Effect> effects, Consumer<List<Effect>> change) {
        this.change = change;
        set(effects);
    }

    /** Only shows up after the next show(). */
    void set(List<Effect> list) {
        effects.clear();
        effects.addAll(list);
        selected = effects.size() - 1;
        picking = false;
    }

    void show(int x, int y, int width, int bottom, Consumer<AbstractWidget> add) {
        if (rows != null) scroll = rows.scrollAmount();
        newButton = Button.builder(Component.empty(), b -> pick(!picking)).bounds(x, y, 62, BUTTON).build();
        deleteButton = Button.builder(Component.literal("Delete Effect"), b -> delete()).bounds(x + 64, y, width - 64, BUTTON).build();
        rows = new Rows(x, y + BUTTON + 4, width, bottom - y - BUTTON - 4);
        add.accept(newButton);
        add.accept(deleteButton);
        add.accept(rows);
        fill();
        rows.setScrollAmount(scroll);
    }

    /** Nothing can be changed while the microphone is on. */
    void setEnabled(boolean value) {
        enabled = value;
        refresh();
    }

    private void refresh() {
        if (rows == null) return;
        newButton.setMessage(Component.literal(picking ? "Cancel" : "New Effect"));
        newButton.active = enabled && (picking || effects.size() < Effects.MAX && !kinds().isEmpty());
        deleteButton.active = enabled && !picking && selected >= 0;
        for (Row row : rows.children()) for (AbstractWidget w : row.widgets) w.active = enabled;
    }

    /** What the host allows, in the usual order. */
    private static List<Effect.Kind> kinds() { return Arrays.stream(Effect.Kind.values()).filter(ClientOptions.allowedEffects()::contains).toList(); }

    private void fill() {
        List<Row> all = new ArrayList<>();
        if (picking) for (Effect.Kind kind : kinds()) all.add(new Row(kind));
        else for (int i = 0; i < effects.size(); i++) all.add(new Row(i));
        rows.fill(all);
        refresh();
    }

    private void pick(boolean value) {
        picking = value;
        fill();
        rows.setScrollAmount(0);
    }

    private void add(Effect.Kind kind) {
        effects.add(Effect.of(kind));
        selected = effects.size() - 1;
        pick(false);
        rows.setScrollAmount(rows.maxScrollAmount());
        change.accept(effects);
    }

    private void delete() {
        effects.remove(selected);
        // the next one, so that several can be deleted in a row
        selected = Math.min(selected, effects.size() - 1);
        fill();
        rows.setScrollAmount(rows.scrollAmount());
        change.accept(effects);
    }

    private void select(int index) {
        selected = index;
        refresh();
    }

    private final class Rows extends ContainerObjectSelectionList<Row> {
        Rows(int x, int y, int width, int height) {
            super(Minecraft.getInstance(), width, height, y, SLIDER);
            setX(x);
            centerListVertically = false;
        }

        void fill(List<Row> all) {
            clearEntries();
            for (Row row : all) addEntry(row, row.height());
        }

        @Override public int getRowLeft() { return getX(); }
        @Override public int getRowWidth() { return getWidth() - 7; }
        @Override protected int scrollBarX() { return getRight() - 6; }
        @Override protected void extractListSeparators(GuiGraphicsExtractor ctx) {}
        @Override protected void extractListBackground(GuiGraphicsExtractor ctx) { ctx.fill(getX(), getY(), getRight(), getBottom(), Styles.panel(0x60000000)); }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor ctx) {
            super.extractWidgetRenderState(ctx);
            if (!children().isEmpty()) return;
            Font font = Minecraft.getInstance().font;
            int y = getY() + 6;
            for (var line : font.split(Component.literal(kinds().isEmpty() ? "The host doesn't allow any effects in this world." : "Effects change how your recording sounds."), getWidth() - 12)) {
                ctx.text(font, line, getX() + 6, y, 0xFFAAAAAA, false);
                y += 10;
            }
        }
    }

    /** Either an effect with its settings below, or a kind to choose. */
    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final int index;
        private final List<AbstractWidget> widgets = new ArrayList<>();

        Row(Effect.Kind kind) {
            index = -1;
            widgets.add(Button.builder(Component.literal(kind.title), b -> add(kind)).size(rows.getRowWidth() - 2, 16)
                    .tooltip(Tooltip.create(Component.literal(kind.description))).build());
        }

        Row(int index) {
            this.index = index;
            Effect effect = effects.get(index);
            for (int i = 0; i < effect.kind().settings.size(); i++) {
                int setting = i;
                widgets.add(EffectSlider.setting(rows.getRowWidth() - 8, effect.kind().settings.get(i), effect.values().get(i), value -> {
                    effects.set(index, effects.get(index).with(setting, value));
                    change.accept(effects);
                }));
            }
        }

        private boolean isKind() { return index < 0; }

        int height() { return isKind() ? SLIDER : TITLE + widgets.size() * SLIDER + 4; }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (!isKind() && enabled) select(index);
            return super.mouseClicked(event, doubleClick) || !isKind();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor ctx, boolean hovered) {
            int x = getX() + 1, y = getY();
            if (!isKind()) {
                int color = index == selected ? Styles.mark(0xFFFFFF55) : hovered ? Styles.text(0xFFAAAAAA) : Styles.line(0xFF555555);
                ctx.fill(getX(), y, getX() + getWidth(), y + getHeight() - 1, color);
                ctx.fill(getX() + 1, y + 1, getX() + getWidth() - 1, y + getHeight() - 2, Styles.solid(0xFF20242E));
                ctx.text(Minecraft.getInstance().font, Component.literal(index + 1 + ". " + effects.get(index).kind().title), getX() + 4, y + 3, index == selected ? 0xFFFFFF55 : 0xFFFFFFFF);
                x = getX() + 4;
                y += TITLE;
            }
            for (AbstractWidget w : widgets) {
                w.setPosition(x, y);
                w.extractRenderState(ctx);
                y += SLIDER;
            }
        }

        @Override public List<AbstractWidget> children() { return widgets; }
        @Override public List<AbstractWidget> narratables() { return widgets; }
    }
}
