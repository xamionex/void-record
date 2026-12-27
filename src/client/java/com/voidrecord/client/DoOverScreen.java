package com.voidrecord.client;

import com.voidrecord.RecordOption;
import com.voidrecord.SoundKeys;
import com.voidrecord.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.*;

/** All sounds of this world, for listening to them and recording them again. */
public class DoOverScreen extends Screen {
    enum Filter { RECORDED, HEARD, ALL }

    /** These stay the same after recording something. */
    private static Filter filter = Filter.RECORDED;
    private static String search = "";
    private static double scrolled;

    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 33, 58);
    private SoundList list;
    private EditBox searchBox;

    public DoOverScreen(Screen parent) {
        super(Component.translatable("voidrecord.do_over_sounds"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Tabs.add(layout, parent, false);
        list = layout.addToContents(new SoundList());
        LinearLayout footer = layout.addToFooter(LinearLayout.vertical().spacing(4));
        LinearLayout top = footer.addChild(LinearLayout.horizontal().spacing(4));
        searchBox = top.addChild(new EditBox(font, 150, 20, Component.translatable("voidrecord.search")));
        searchBox.setHint(Component.translatable("voidrecord.search").withStyle(EditBox.SEARCH_HINT_STYLE));
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text;
            list.fill();
            list.setScrollAmount(0);
        });
        top.addChild(CycleButton.<Filter>builder(f -> Component.translatable("voidrecord.filter." + f.name().toLowerCase(Locale.ROOT)), filter)
                .withValues(Filter.values()).displayOnlyValue().create(0, 0, 150, 20, Component.translatable("voidrecord.filter"), (b, value) -> {
                    filter = value;
                    list.fill();
                    list.setScrollAmount(0);
                }));
        LinearLayout bottom = footer.addChild(LinearLayout.horizontal().spacing(4));
        Button imports = bottom.addChild(Button.builder(Component.translatable("voidrecord.import"), b -> minecraft.gui.setScreen(new ImportScreen(parent))).width(150).build());
        imports.active = ClientOptions.editable();
        imports.setTooltip(Tooltip.create(Component.translatable("voidrecord.import.description")));
        bottom.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(150).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
        list.setScrollAmount(scrolled);
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        if (list != null) list.updateSize(width, layout);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public void removed() {
        if (list != null) scrolled = list.scrollAmount();
        Playback.stop();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        super.extractRenderState(ctx);
        if (list.children().isEmpty())
            ctx.centeredText(font, Component.translatable(search.isBlank() ? "voidrecord.empty." + filter.name().toLowerCase(Locale.ROOT) : "voidrecord.nothing_found"),
                    width / 2, layout.getHeaderHeight() + layout.getContentHeight() / 2 - 4, 0xFFAAAAAA);
    }

    private static List<Identifier> sounds() {
        Collection<Identifier> all = switch (filter) {
            case RECORDED -> ClientTakes.recorded();
            case HEARD -> Hearing.heard().stream().filter(key -> !ClientTakes.isRecorded(key)).toList();
            case ALL -> BuiltInRegistries.SOUND_EVENT.keySet().stream()
                    .filter(key -> SoundKeys.isValid(key) && (ClientTakes.isRecorded(key) || ClientOptions.is(RecordOption.INCLUDE_MUSIC_AND_MENUS) || !SoundKeys.isMusicOrMenu(key))).toList();
        };
        String[] words = search.toLowerCase(Locale.ROOT).trim().split("\\s+");
        return all.stream().filter(key -> {
            Voice voice = ClientTakes.voice(key);
            String text = (SoundKeys.displayName(key) + " " + key + " " + (voice == null ? "" : voice.player())).toLowerCase(Locale.ROOT);
            return Arrays.stream(words).allMatch(text::contains);
        }).sorted(Comparator.comparing(SoundKeys::displayName).thenComparing(Identifier::toString)).toList();
    }

    private class SoundList extends ContainerObjectSelectionList<SoundEntry> {
        SoundList() {
            super(DoOverScreen.this.minecraft, DoOverScreen.this.width, layout.getContentHeight(), layout.getHeaderHeight(), 26);
            centerListVertically = false;
            fill();
        }

        void fill() { replaceEntries(sounds().stream().map(SoundEntry::new).toList()); }

        @Override
        public int getRowWidth() { return Math.min(400, width - 30); }
    }

    private class SoundEntry extends ContainerObjectSelectionList.Entry<SoundEntry> {
        private final Component name, details;
        private final Button play, doOver;

        SoundEntry(Identifier key) {
            Voice voice = ClientTakes.voice(key);
            name = Component.literal(SoundKeys.displayName(key));
            String by = voice == null || voice.player().isEmpty() ? "" : " by " + voice.player();
            details = Component.literal(voice == null ? "Not recorded yet" : voice.isImported() ? "Imported, recorded" + by
                    : "Recorded" + by + (voice.score() >= 0 ? String.format(Locale.ROOT, ", %.1f%%", voice.score()) : ""));
            play = Button.builder(Component.literal("Play"), b -> play(key)).size(50, 20).build();
            play.setTooltip(Tooltip.create(Component.literal(voice == null ? "Plays the normal sound." : "Plays the recording.")));
            doOver = Button.builder(Component.literal(voice == null ? "Record" : "Do-over"), b -> Hearing.choose(key)).size(60, 20).build();
        }

        private static void play(Identifier key) {
            if (ClientTakes.take(key) != null) {
                Playback.play(ClientTakes.take(key).toPcm());
                return;
            }
            Screen screen = Minecraft.getInstance().gui.screen();
            Originals.load(key).thenAcceptAsync(variants -> {
                if (!variants.isEmpty() && Minecraft.getInstance().gui.screen() == screen) Playback.play(variants.get((int) (Math.random() * variants.size())));
            }, Minecraft.getInstance());
        }

        @Override
        public void extractContent(GuiGraphicsExtractor ctx, boolean hovered) {
            doOver.setPosition(getContentRight() - 60, getContentY() + 1);
            play.setPosition(getContentRight() - 114, getContentY() + 1);
            ctx.enableScissor(getContentX(), getContentY(), getContentRight() - 118, getContentBottom());
            ctx.text(font, name, getContentX() + 2, getContentY() + 2, 0xFFFFFFFF);
            ctx.text(font, details, getContentX() + 2, getContentY() + 12, 0xFF888888, false);
            ctx.disableScissor();
            play.extractRenderState(ctx);
            doOver.extractRenderState(ctx);
        }

        @Override public List<? extends GuiEventListener> children() { return List.of(play, doOver); }
        @Override public List<? extends NarratableEntry> narratables() { return List.of(play, doOver); }
    }
}
