package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.client.compat.Graphics;
import com.voidrecord.client.compat.Input;
import com.voidrecord.client.compat.ModScreen;
import com.voidrecord.client.style.Styles;
import com.voidrecord.client.style.Tutorial;
import com.voidrecord.RecordOption;
import com.voidrecord.SoundKeys;
import com.voidrecord.Voice;
import com.voidrecord.audio.*;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** The recorder: the original sound on the left, yours on the right. */
public class RecordScreen extends ModScreen {
    private static final int GREEN = 0xFF55FF55, YELLOW = 0xFFFFFF55, RED = 0xFFFF5555, GRAY = 0xFFCCCCCC, DARK = 0xFFAAAAAA;
    private static final String HINT = "Q = play original  |  R = record  |  F = play yours", GAME_HINT = HINT + "  |  V = in the game";
    private static final int COUNTDOWN = 3;

    /**
     * @param sound null if there was nothing to hear
     * @param plain without the effects, which are saved separately
     */
    private record Result(Pcm sound, Pcm plain, Effects effects, float score, int variant) {}

    private final Identifier key;
    private final boolean fromList;
    private List<Pcm> originals;
    private int variant;
    /** Exactly what the microphone heard. Everything else starts from this, so effects can be changed later. */
    private Pcm raw;
    private Result result;
    private Effects effects = Effects.NONE;
    /** The game may not change its pitch. This stays when it's recorded again. */
    private boolean steady = !ClientOptions.is(RecordOption.GAME_EFFECTS);
    /** The same as the result, but as another object, so that playing one doesn't count as playing the other. It sounds different because of the pitch. */
    private Pcm inGame;
    private GameSound game;
    private int calculations;
    private Microphone mic;
    private long countdownEnd;
    private boolean closed, micFailed;
    /** Only the first time, or null. */
    private Tutorial tutorial;

    // layout
    /** Not enough space for the long labels. */
    private boolean narrow;
    /** Is there room for the effects next to everything else? In small windows they take the place of the original while they're open. */
    private boolean roomy, effectsOpen;
    private final EffectsPanel panel = new EffectsPanel(List.of(), list -> setEffects(new Effects(list)));
    private int middle, half, leftX, rightX, waveY, waveH, gameY, gameH;
    /** Is there a second wave with game effects? */
    private boolean showsGame;
    private Button playGameButton, playButton, variantButton, playTakeButton, recordButton, completeButton;
    private float[] originalWave, takeWave, gameWave;

    RecordScreen(Identifier key, boolean fromList) {
        super(Component.literal("Create sound for: " + SoundKeys.displayName(key)));
        this.key = key;
        this.fromList = fromList;
        Originals.load(key).thenAcceptAsync(loaded -> {
            originals = loaded;
            originalWave = null;
            calculate();
        }, minecraft);
    }

    public Identifier key() { return key; }
    public float score() { return result == null ? -1 : result.score; }
    public boolean isRecording() { return mic != null; }
    public boolean isReady() { return originals != null; }
    public boolean isComplete() { return result != null && result.sound != null && (required() == 0 || result.score >= required()); }

    private static int required() { return ClientOptions.get(RecordOption.REQUIRED_MATCH); }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        roomy = width - EffectsPanel.SPACE >= 320;
        middle = (roomy ? width - EffectsPanel.SPACE : width) / 2;
        half = Math.min(middle - 16, 260);
        narrow = half < 226;
        leftX = middle - 8 - half;
        rightX = middle + 8;
        waveY = 74;
        showsGame = hasGameEffects();
        waveH = showsGame ? Math.clamp((height - waveY - 98) * 5 / 8, 30, 130) : Math.clamp(height - waveY - 104, 30, 130);
        gameY = waveY + waveH + 52;
        gameH = waveH * 3 / 5;
        originalWave = null;
        takeWave = null;
        gameWave = null;
        int row = waveY + waveH + 6;
        playButton = addRenderableWidget(Button.builder(Component.literal("Play"), b -> playOriginal()).bounds(0, row, 60, 20).build());
        variantButton = addRenderableWidget(Button.builder(Component.empty(), b -> nextVariant()).bounds(0, row, 76, 20)
                .tooltip(Tooltip.create(Component.literal("The game picks one of these every time. You can match any of them."))).build());
        playTakeButton = addRenderableWidget(Button.builder(Component.literal("Play"), b -> playTake()).bounds(0, row, 60, 20).build());
        recordButton = addRenderableWidget(Button.builder(Component.empty(), b -> toggleRecording()).bounds(0, row, 60, 20).build());
        completeButton = addRenderableWidget(Button.builder(Component.literal("Complete").withStyle(ChatFormatting.GREEN), b -> complete()).bounds(0, row, 70, 20).build());
        int w = Math.min(half, 236);
        int x = rightX + (half - w) / 2, play = showsGame ? 44 : 0;
        addRenderableWidget(new GameEffectsButton(x, row + 26, w - play, () -> steady, v -> {
            steady = v;
            Playback.stop();
            rebuildWidgets(); // makes room for the second wave
        }));
        playGameButton = null;
        if (showsGame) playGameButton = addRenderableWidget(Button.builder(Component.literal("Play"), b -> playInGame()).bounds(x + w - 40, row + 26, 40, 16)
                .tooltip(Tooltip.create(Component.literal("How it can sound in the game, right next to you. The pitch is a different one every time."))).build());
        int bottomX = middle - (roomy ? 92 : 126);
        if (!roomy) bottomX += 68; // the button for the effects comes first
        addRenderableWidget(Button.builder(Component.literal("Later"), b -> onClose()).bounds(bottomX, height - 26, 48, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Let someone else do this"), b -> {
            Hearing.pass(key);
            onClose();
        }).bounds(bottomX + 50, height - 26, 134, 20).tooltip(Tooltip.create(Component.literal("You can't record this for 2 minutes"))).build());
        if (roomy) panel.show(width - EffectsPanel.WIDTH - 8, 34, EffectsPanel.WIDTH, height - 8, this::addRenderableWidget);
        else {
            if (effectsOpen) panel.show(leftX, 34, half, height - 44, this::addRenderableWidget);
            addRenderableWidget(Button.builder(Component.literal(effectsOpen ? "< Original" : "Effects"), b -> {
                effectsOpen = !effectsOpen;
                rebuildWidgets();
            }).bounds(middle - 126, height - 26, 66, 20).build());
        }
        refresh();
        if (tutorial == null && !SetupScreen.SKIP && !PersonalOptions.tutorialDone) tutorial = createTutorial();
    }

    private Tutorial createTutorial() {
        Tutorial t = new Tutorial(this, font, () -> {
            PersonalOptions.tutorialDone = true;
            PersonalOptions.save();
        });
        t.add("original", () -> new ScreenRectangle(leftX, 34, half, waveY + waveH + 26 - 34));
        t.add("record", () -> recordButton.getRectangle());
        t.add(required() > 0 ? "yours" : "yours_free", () -> new ScreenRectangle(rightX, 34, half, waveY + waveH + 26 - 34));
        if (showsGame) t.add("in_game", () -> new ScreenRectangle(rightX, waveY + waveH + 32, half, gameY + gameH - waveY - waveH - 32));
        t.add("effects", () -> roomy ? new ScreenRectangle(width - EffectsPanel.WIDTH - 8, 34, EffectsPanel.WIDTH, height - 42) : new ScreenRectangle(middle - 126, height - 26, 66, 20));
        t.add("later", () -> new ScreenRectangle(middle - (roomy ? 92 : 58), height - 26, 184, 20));
        return t.add("do_over", () -> null);
    }

    private boolean hasGameEffects() { return !ClientTakes.isSteady(steady); }

    private boolean showsOriginal() { return roomy || !effectsOpen; }

    /** Puts buttons next to each other in the middle of one side. */
    private static void arrange(int x, int width, Button... buttons) {
        int total = -4;
        for (Button b : buttons) if (ClientCompat.isVisible(b)) total += b.getWidth() + 4;
        int at = x + (width - total) / 2;
        for (Button b : buttons) {
            if (!ClientCompat.isVisible(b)) continue;
            b.setX(at);
            at += b.getWidth() + 4;
        }
    }

    private void refresh() {
        if (playButton == null) return;
        boolean busy = mic != null || countdownEnd != 0, done = isComplete() && !busy;
        playButton.active = !busy && originals != null && !originals.isEmpty();
        ClientCompat.setVisible(playButton, showsOriginal());
        ClientCompat.setVisible(variantButton, showsOriginal() && originals != null && originals.size() > 1);
        variantButton.active = !busy;
        if (ClientCompat.isVisible(variantButton)) variantButton.setMessage(Component.literal("Variant " + (variant + 1) + "/" + originals.size()));
        playTakeButton.active = !busy && result != null && result.sound != null;
        if (playGameButton != null) playGameButton.active = playTakeButton.active;
        recordButton.setMessage(busy ? Component.literal("Stop").withStyle(ChatFormatting.RED) : Component.literal(!done ? "Record" : narrow ? "Again" : "Record Again"));
        recordButton.setWidth(!done ? 60 : narrow ? 42 : 84);
        playTakeButton.setWidth(done && narrow ? 38 : 60);
        completeButton.setWidth(narrow ? 56 : 70);
        ClientCompat.setVisible(completeButton, done);
        panel.setEnabled(!busy);
        arrange(leftX, half, playButton, variantButton);
        arrange(rightX, half, playTakeButton, recordButton, completeButton);
    }

    // ------------------------------------------------------------------ sounds

    private Pcm original() { return originals == null || originals.isEmpty() ? null : originals.get(variant); }

    private void playOriginal() {
        if (original() != null) Playback.play(original());
    }

    private void nextVariant() {
        variant = (variant + 1) % originals.size();
        originalWave = null;
        takeWave = null;
        gameWave = null;
        playOriginal();
        refresh();
    }

    private void playTake() {
        if (result != null && result.sound != null) Playback.play(result.sound);
    }

    /** Like the next time that someone hears it in the game. */
    private void playInGame() {
        if (inGame == null) return;
        game = GameSound.next(key);
        gameWave = null;
        Playback.play(inGame, game);
    }

    private void setEffects(Effects changed) {
        effects = changed;
        calculate();
        refresh();
    }

    private void toggleRecording() {
        if (mic != null) {
            finishRecording();
        } else if (countdownEnd != 0) {
            countdownEnd = 0;
        } else {
            Playback.stop();
            if (PersonalOptions.countdown) countdownEnd = Util.getMillis() + COUNTDOWN * 1000L;
            else startRecording();
        }
        refresh();
    }

    private void startRecording() {
        countdownEnd = 0;
        micFailed = false;
        float longest = 0;
        if (originals != null) for (Pcm p : originals) longest = Math.max(longest, p.seconds());
        mic = Microphone.record(Math.clamp((int) Math.ceil(longest * 2 + 3), 6, Take.MAX_SECONDS));
    }

    private void finishRecording() {
        Pcm heard = mic.result();
        micFailed = mic.failed();
        mic.stop();
        mic = null;
        if (micFailed) return;
        raw = heard;
        calculate();
    }

    /** Cleans and compares the recording on another thread. */
    private void calculate() {
        if (raw == null || originals == null) return;
        int number = ++calculations;
        Pcm input = raw;
        Effects using = effects;
        List<Pcm> compare = originals;
        Cleaner.Mode mode = PersonalOptions.cleaning;
        CompletableFuture.supplyAsync(() -> calculate(input, using, compare, mode), Util.backgroundExecutor()).thenAcceptAsync(done -> {
            if (number != calculations || mic != null) return; // something newer is on its way
            result = done;
            inGame = done.sound == null ? null : new Pcm(done.sound.rate(), done.sound.samples());
            game = GameSound.next(key);
            gameWave = null;
            if (done.sound != null && !compare.isEmpty() && variant != done.variant) {
                variant = done.variant;
                originalWave = null;
            }
            takeWave = null;
            refresh();
        }, minecraft);
    }

    private static Result calculate(Pcm input, Effects effects, List<Pcm> originals, Cleaner.Mode mode) {
        Pcm clean = Cleaner.clean(input, mode);
        if (clean == null) return new Result(null, null, effects, 0, 0);
        Pcm changed = effects.apply(clean).limit(Take.MAX_SECONDS);
        float best = -1;
        int variant = 0;
        for (int i = 0; i < originals.size(); i++) {
            float score = Scorer.score(originals.get(i), changed);
            if (score > best) {
                best = score;
                variant = i;
            }
        }
        // about as loud as the original, but very quiet ones would only be noise
        float level = originals.isEmpty() ? 0.12f : Math.clamp(Cleaner.level(originals.get(variant)), 0.05f, 0.25f);
        // the same number that's on the screen decides
        Pcm plain = Cleaner.normalize(clean, level);
        // from exactly what gets saved, so that it can't sound different later
        Pcm sound = new Tuning(effects, false).apply(Take.of(plain).toPcm());
        return new Result(sound, plain, effects, originals.isEmpty() ? 100 : Math.round(best * 10) / 10f, variant);
    }

    // ------------------------------------------------------------------ closing

    private void complete() {
        if (!isComplete()) return;
        closed = true;
        // older servers get the effects as a part of the sound
        boolean separate = ClientTakes.canHaveEffects();
        Take take = Take.of(separate ? result.plain : result.sound);
        Tuning tuning = new Tuning(separate ? result.effects : Effects.NONE, steady);
        ClientPlayNetworking.send(separate ? new Payloads.SubmitTuned(key, result.score, take, tuning) : new Payloads.SubmitTake(key, result.score, take));
        // the list pauses the game, so the answer of the server may take a while
        ClientTakes.accept(key, new Voice(minecraft.player.getName().getString(), required() > 0 ? result.score : Voice.UNSCORED), take);
        if (separate) ClientTakes.tune(key, tuning);
        else if (steady) ClientTakes.change(key, tuning);
        Hearing.onClosed(key, true);
        leave();
    }

    /** Tells the server that someone else can record this now. */
    void cancel() {
        if (closed) return;
        closed = true;
        Hearing.onClosed(key, false);
        if (ClientPlayNetworking.canSend(Payloads.CancelRecord.ID)) ClientPlayNetworking.send(new Payloads.CancelRecord(key));
    }

    @Override
    public void onClose() {
        cancel();
        leave();
    }

    private void leave() { ClientCompat.open(fromList ? new DoOverScreen(null) : null); }

    @Override
    public void removed() {
        countdownEnd = 0;
        if (mic != null) finishRecording();
        Playback.stop();
        if (!closed) Hearing.onReplaced(this);
        super.removed();
    }

    @Override
    public void tick() {
        if (showsGame != hasGameEffects()) rebuildWidgets(); // the host can change it at any time
        if (countdownEnd != 0 && Util.getMillis() >= countdownEnd) {
            startRecording();
            refresh();
        }
        if (mic != null && (mic.isFull() || mic.failed())) {
            finishRecording();
            refresh();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return tutorial != null && tutorial.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        return tutorial != null && tutorial.mouseScrolled(mx, my) || super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (tutorial != null && tutorial.keyPressed(event)) return true;
        switch (Input.letter(event)) {
            case 'r' -> toggleRecording();
            case 'q' -> { if (playButton.active) playOriginal(); }
            case 'f' -> { if (playTakeButton.active) playTake(); }
            case 'v' -> { if (playGameButton != null && playGameButton.active) playInGame(); }
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ drawing

    private static String seconds(float s) { return String.format(Locale.ROOT, "%.1fs", s); }

    @Override
    protected void draw(Graphics ctx) {
        super.draw(ctx);
        Shapes shapes = new Shapes(ctx);
        String progress = fromList ? null : Hearing.progress();
        ctx.centeredText(font, Component.literal("Create sound for: ").append(Component.literal(SoundKeys.displayName(key)).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(progress == null ? "" : " (" + progress + ")").withStyle(ChatFormatting.GREEN)), middle, 8, 0xFFFFFFFF);
        ctx.centeredText(font, Component.literal("Everyone in this world will hear it like this.").withStyle(ChatFormatting.GRAY), middle, 18, 0xFFFFFFFF);
        shapes.fill(middle, 34, middle + 1, showsGame ? gameY + gameH + 1 : waveY + waveH + 48, Styles.line(0x60FFFFFF));
        if (showsOriginal()) ctx.text(font, "Original:", leftX, 36, GRAY);
        ctx.text(font, "Yours:", rightX, 36, GRAY);
        for (int x : showsOriginal() ? new int[]{leftX, rightX} : new int[]{rightX}) {
            shapes.fill(x - 1, waveY - 1, x + half + 1, waveY + waveH + 1, Styles.line(0xFF000000));
            shapes.fill(x, waveY, x + half, waveY + waveH, Styles.solid(0xFF20242E));
        }
        if (showsOriginal()) drawOriginal(ctx, shapes);
        drawTake(ctx, shapes);
        if (required() > 0 && result != null && mic == null) drawScore(ctx);
        if (showsGame) drawInGame(ctx, shapes);
        String hint = showsGame && font.width(GAME_HINT) <= middle * 2 - 8 ? GAME_HINT : HINT;
        ctx.centeredText(font, Component.literal(hint), middle, height - 38, DARK);
        if (tutorial != null) tutorial.draw(ctx);
    }

    private void drawScore(Graphics ctx) {
        String mine = String.format(Locale.ROOT, "%.1f%%", result.score), needed = "/" + required() + "%";
        // twice as big as normal text
        ctx.push();
        ctx.translate(rightX + half / 2f - font.width(mine + needed), 50);
        ctx.scale(2, 2);
        ctx.text(font, mine, 0, 0, isComplete() ? GREEN : result.score > required() * 0.7f ? YELLOW : RED);
        ctx.text(font, needed, font.width(mine), 0, GRAY);
        ctx.pop();
    }

    /** All waves have the same scale, so you can see which one is longer. */
    private float scale() {
        float a = original() == null ? 0 : original().seconds(), b = result == null || result.sound == null ? 0 : result.sound.seconds();
        if (showsGame) b /= Math.min(1, Math.min(game == null ? 1 : game.pitch, GameSound.lowest(key)));
        return Math.max(0.1f, Math.max(a, b));
    }

    private void drawWave(Shapes shapes, float[] wave, Pcm pcm, int x, int y, int h, int color, int bright) {
        shapes.fill(x, y + h / 2, x + half, y + h / 2 + 1, Styles.line(0x30FFFFFF));
        float position = Playback.position(pcm);
        int played = position < 0 ? 0 : (int) (position / pcm.seconds() * wave.length);
        shapes.wave(wave, 0.92f / Math.max(0.01f, pcm.peak()), x, y + h / 2, h, Styles.mark(color), Styles.mark(bright), played);
        if (position >= 0) shapes.fill(x + played, y, x + played + 1, y + h, Styles.text(0xFFFFFFFF));
    }

    private void drawOriginal(Graphics ctx, Shapes shapes) {
        Pcm pcm = original();
        if (pcm == null) {
            ctx.centeredText(font, Component.literal(originals == null ? "Loading..." : "This one has no sound, so anything goes."), leftX + half / 2, waveY + waveH / 2 - 4, GRAY);
            return;
        }
        int w = Math.max(1, Math.round(pcm.seconds() / scale() * half));
        if (originalWave == null || originalWave.length != w) originalWave = Shapes.columns(pcm, w);
        drawWave(shapes, originalWave, pcm, leftX, waveY, waveH, 0xFF4C8DFF, 0xFFA9C9FF);
        String length = seconds(pcm.seconds());
        ctx.text(font, length, leftX + half - font.width(length), 36, DARK);
    }

    /** The same sound at the pitch and volume of the last time it was played. Higher is also faster. */
    private void drawInGame(Graphics ctx, Shapes shapes) {
        shapes.fill(rightX - 1, gameY - 1, rightX + half + 1, gameY + gameH + 1, Styles.line(0xFF000000));
        shapes.fill(rightX, gameY, rightX + half, gameY + gameH, Styles.solid(0xFF20242E));
        if (inGame == null || mic != null || countdownEnd != 0) {
            ctx.centeredText(font, Component.literal("How it sounds in the game"), rightX + half / 2, gameY + gameH / 2 - 4, DARK);
            return;
        }
        float seconds = inGame.seconds() / game.pitch;
        int w = Math.clamp(Math.round(seconds / scale() * half), 1, half);
        if (gameWave == null || gameWave.length != w) gameWave = Shapes.columns(inGame, w);
        drawWave(shapes, gameWave, inGame, rightX, gameY, gameH, 0xFFB07CE8, 0xFFE2CCFF);
        int percent = Math.round((game.pitch - 1) * 100);
        String about = (percent == 0 ? "Same pitch" : Math.abs(percent) + (percent > 0 ? "% higher" : "% lower"));
        int loud = Math.round(game.volume() * 100);
        if (loud < 100) about += ", " + loud + "% volume";
        String full = about + ", " + seconds(seconds);
        // in small windows the volume matters more than the length, and both would cover the wave
        if (loud == 100 || font.width(full) <= half * 3 / 5) about = full;
        // most sounds get quiet at the end, so there's nothing below it
        ctx.text(font, about, rightX + half - font.width(about) - 2, gameY + 2, GRAY);
    }

    private void drawTake(Graphics ctx, Shapes shapes) {
        int middle = rightX + half / 2, y = waveY + waveH / 2 - 4;
        if (countdownEnd != 0) {
            ctx.centeredText(font, Component.literal(String.valueOf((countdownEnd - Util.getMillis()) / 1000 + 1)), middle, y, YELLOW);
        } else if (mic != null) {
            float[] levels = mic.levels();
            int total = Math.round(mic.maxSeconds() * Microphone.LEVELS), last = 0;
            // quiet voices should be easy to see too, but not the noise of a silent room
            float loudest = 0.2f;
            for (float l : levels) loudest = Math.max(loudest, l);
            for (int i = 0; i < levels.length; i++) {
                int end = (i + 1) * half / total, loud = Math.round(levels[i] / loudest * 0.92f * waveH / 2);
                shapes.fill(rightX + last, waveY + waveH / 2 - loud, rightX + end, waveY + waveH / 2 + loud + 1, 0xFFFF6B6B);
                last = end;
            }
            ctx.text(font, Component.literal("Recording " + seconds(mic.seconds()) + " / " + seconds(mic.maxSeconds())), rightX, 54, RED);
        } else if (micFailed) {
            ctx.centeredText(font, Component.literal("Could not open your microphone."), middle, y - 5, RED);
            ctx.centeredText(font, Component.literal("You can choose another one in the options."), middle, y + 6, GRAY);
        } else if (raw == null) {
            ctx.centeredText(font, Component.literal("Press Record and make the sound!"), middle, y, GRAY);
        } else if (result == null) {
            ctx.centeredText(font, Component.literal("Comparing..."), middle, y, GRAY);
        } else if (result.sound == null) {
            ctx.centeredText(font, Component.literal("Didn't hear anything. Try again, a bit louder."), middle, y, YELLOW);
        } else {
            Pcm pcm = result.sound;
            int w = Math.max(1, Math.round(pcm.seconds() / scale() * half));
            if (takeWave == null || takeWave.length != w) takeWave = Shapes.columns(pcm, w);
            drawWave(shapes, takeWave, pcm, rightX, waveY, waveH, isComplete() ? 0xFF4CC26A : 0xFFE0A030, isComplete() ? 0xFFB5F0C4 : 0xFFFFDFA0);
            String length = seconds(pcm.seconds());
            ctx.text(font, length, rightX + half - font.width(length), 36, DARK);
        }
    }
}
