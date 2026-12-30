package com.voidrecord.client;

import com.voidrecord.client.style.Styles;
import com.voidrecord.RecordOption;
import com.voidrecord.audio.Effect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Whether the game changes the pitch of recordings, and which effects players can use. Everyone can look at it, but only the host and operators can change it. */
public class EffectOptionsScreen extends Screen {
    private static final int HEADER = 33, FOOTER = 58, WIDTH = 310, HALF = 153, ROW = 18, LIST = 62;

    private final Screen parent;
    private final Set<Effect.Kind> selected = EnumSet.noneOf(Effect.Kind.class);
    /** Choosing from the ones that aren't allowed yet. */
    private boolean adding;
    /** What the list was made from, because another operator can change it at the same time. */
    private Set<Effect.Kind> shown = Set.of();
    private boolean canChange;
    private Kinds list;
    private Button selectedButton;

    public EffectOptionsScreen(Screen parent) {
        super(text("effects"));
        this.parent = parent;
    }

    private static Component text(String id, Object... values) { return Component.translatable("options.voidrecord." + id, values); }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, HEADER, FOOTER);
        Tabs.add(layout, parent, Tabs.Tab.EFFECTS, width);
        layout.arrangeElements();
        layout.visitWidgets(this::addRenderableWidget);

        int x = (width - WIDTH) / 2, right = x + WIDTH - HALF, y = height - FOOTER + 7;
        shown = ClientOptions.allowedEffects();
        canChange = ClientOptions.canAllowEffects();
        adding &= canChange;
        List<Effect.Kind> kinds = Arrays.stream(Effect.Kind.values()).filter(kind -> shown.contains(kind) != adding).toList();
        selected.retainAll(kinds);
        addRenderableWidget(Button.builder(adding ? CommonComponents.GUI_CANCEL : CommonComponents.GUI_DONE, b -> onClose()).bounds(x, y + 24, WIDTH, 20).build());
        list = null;
        if (!ClientOptions.isActive()) return;

        addSwitch(RecordOption.GAME_EFFECTS, x, HEADER + 4);
        addSwitch(RecordOption.TOGGLE_GAME_EFFECTS, x, HEADER + 26);
        int top = HEADER + LIST;
        list = addRenderableWidget(new Kinds(x, top, WIDTH, height - FOOTER - top, kinds));
        if (adding) {
            selectedButton = addRenderableWidget(Button.builder(Component.empty(), b -> allow(selected)).bounds(x, y, HALF, 20).build());
            addRenderableWidget(Button.builder(text("allowed_effects.add_all"), b -> allow(kinds)).bounds(right, y, HALF, 20).build()).active = !kinds.isEmpty();
        } else {
            Button add = addRenderableWidget(Button.builder(text("allowed_effects.add"), b -> show(true)).bounds(x, y, HALF, 20).build());
            add.active = canChange && shown.size() < Effect.Kind.values().length;
            selectedButton = addRenderableWidget(Button.builder(Component.empty(), b -> remove()).bounds(right, y, HALF, 20).build());
        }
        refresh();
    }

    private void addSwitch(RecordOption option, int x, int y) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(ClientOptions.is(option))
                .create(x, y, WIDTH, 20, text(option.id()), (b, on) -> ClientOptions.change(option, on ? 1 : 0));
        button.active = ClientOptions.editable() && ClientOptions.isKnown(option);
        button.setTooltip(Tooltip.create(text(option.id() + ".description")));
        addRenderableWidget(button);
    }

    private void refresh() {
        selectedButton.setMessage(text(adding ? "allowed_effects.add_selected" : "allowed_effects.remove_selected", selected.size()));
        selectedButton.active = !selected.isEmpty();
    }

    private void show(boolean adding) {
        this.adding = adding;
        selected.clear();
        rebuildWidgets();
    }

    private void allow(Iterable<Effect.Kind> more) {
        Set<Effect.Kind> kinds = EnumSet.noneOf(Effect.Kind.class);
        kinds.addAll(ClientOptions.allowedEffects());
        more.forEach(kinds::add);
        ClientOptions.allowEffects(kinds);
        show(false);
    }

    private void remove() {
        Set<Effect.Kind> kinds = EnumSet.noneOf(Effect.Kind.class);
        kinds.addAll(ClientOptions.allowedEffects());
        kinds.removeAll(selected);
        ClientOptions.allowEffects(kinds);
        show(false);
    }

    @Override
    public void tick() {
        if (!shown.equals(ClientOptions.allowedEffects())) rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        super.extractRenderState(ctx);
        if (list == null) {
            ctx.centeredText(font, text("no_world"), width / 2, height / 2 - 4, 0xFFAAAAAA);
            return;
        }
        String title = adding ? "allowed_effects.choose" : canChange ? "allowed_effects" : ClientOptions.editable() ? "allowed_effects.unavailable" : "allowed_effects.host_only";
        ctx.centeredText(font, text(title), width / 2, HEADER + LIST - 12, 0xFFFFFFFF);
        if (list.children().isEmpty()) ctx.centeredText(font, text(adding ? "allowed_effects.all" : "allowed_effects.none"), width / 2, list.getY() + 10, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        if (adding) show(false);
        else minecraft.gui.setScreen(parent);
    }

    private final class Kinds extends ContainerObjectSelectionList<Row> {
        Kinds(int x, int y, int width, int height, List<Effect.Kind> kinds) {
            super(EffectOptionsScreen.this.minecraft, width, height, y, ROW);
            setX(x);
            centerListVertically = false;
            replaceEntries(kinds.stream().map(Row::new).toList());
        }

        @Override public int getRowLeft() { return getX() + 2; }
        @Override public int getRowWidth() { return getWidth() - 11; }
        @Override protected int scrollBarX() { return getRight() - 6; }
        @Override protected void extractListSeparators(GuiGraphicsExtractor ctx) {}
        @Override protected void extractListBackground(GuiGraphicsExtractor ctx) { ctx.fill(getX(), getY(), getRight(), getBottom(), Styles.panel(0x60000000)); }
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final KindButton button;

        Row(Effect.Kind kind) { button = new KindButton(kind); }

        @Override
        public void extractContent(GuiGraphicsExtractor ctx, boolean hovered) {
            button.setPosition(getX(), getY());
            button.setWidth(getWidth());
            button.extractRenderState(ctx);
        }

        @Override public List<KindButton> children() { return List.of(button); }
        @Override public List<KindButton> narratables() { return List.of(button); }
    }

    /** Any number of them can be selected. */
    private final class KindButton extends Button.Plain {
        private final Effect.Kind kind;

        KindButton(Effect.Kind kind) {
            super(0, 0, WIDTH, ROW - 2, Component.literal(kind.title), b -> {
                if (!selected.remove(kind)) selected.add(kind);
                refresh();
            }, DEFAULT_NARRATION);
            this.kind = kind;
            active = canChange;
            setTooltip(Tooltip.create(Component.literal(kind.description)));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor ctx) {
            boolean on = selected.contains(kind);
            int x = getX(), y = getY(), text = x + 6;
            ctx.fill(x, y, getRight(), getBottom(), on ? Styles.mark(0xFFFFFF55) : active && (isHovered() || isFocused()) ? Styles.text(0xFFAAAAAA) : Styles.line(0xFF555555));
            ctx.fill(x + 1, y + 1, getRight() - 1, getBottom() - 1, Styles.solid(0xFF20242E));
            if (active) {
                ctx.fill(x + 4, y + 4, x + 12, y + 12, Styles.text(0xFFAAAAAA));
                ctx.fill(x + 5, y + 5, x + 11, y + 11, Styles.solid(0xFF000000));
                if (on) ctx.fill(x + 6, y + 6, x + 10, y + 10, Styles.mark(0xFFFFFF55));
                text = x + 17;
            }
            ctx.text(font, getMessage(), text, y + 4, on ? 0xFFFFFF55 : 0xFFFFFFFF);
        }
    }
}
