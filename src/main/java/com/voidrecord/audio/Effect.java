package com.voidrecord.audio;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** @param values one for each of the settings of its kind */
public record Effect(Kind kind, List<Integer> values) {
    public record Setting(String name, int min, int max, int step, int byDefault, String unit) {
        public String label(int value) { return name + ": " + value + unit; }
    }

    private interface Filter {
        /** @param in never empty, and must stay as it is */
        float[] apply(float[] in, int rate, int[] values);
    }

    private static Setting percent(String name, int byDefault) { return new Setting(name, 0, 100, 5, byDefault, "%"); }
    private static Setting semitones(String name, int byDefault) { return new Setting(name, -12, 12, 1, byDefault, ""); }

    /** In the order of the picker. */
    public enum Kind {
        PITCH("Pitch", "A higher or lower voice that takes as long as before.", (in, rate, v) -> Filters.shift(in, rate, v[0]),
                semitones("Pitch", 7)),
        /** The samples stay the same here, see Effects.volume(). */
        VOLUME("Volume", "Louder or quieter than the original. It doesn't change your score.", (in, rate, v) -> in.clone(),
                new Setting("Volume", 10, 300, 5, 150, "%")),
        ECHO("Echo", "Repeats it, quieter every time.", (in, rate, v) -> Filters.echo(in, rate * v[0] / 1000, v[1] / 100f, v[2]),
                new Setting("Delay", 50, 800, 10, 170, " ms"), percent("Volume", 45), new Setting("Repeats", 1, 8, 1, 3, "")),
        REVERB("Cave", "Sounds like a large room.", (in, rate, v) -> Filters.reverb(in, rate, v[0] / 100f, v[1] / 100f),
                percent("Size", 50), percent("Volume", 50)),
        REVERSE("Reverse", "Plays it backwards.", (in, rate, v) -> Filters.reverse(in)),
        DEMON("Demon", "Adds a second voice below yours.", (in, rate, v) -> Filters.add(in, Filters.shift(in, rate, -v[0]), v[1] / 100f),
                new Setting("Depth", 1, 12, 1, 12, ""), percent("Volume", 100)),
        CROWD("Crowd", "Turns you into a whole group.", (in, rate, v) -> Filters.crowd(in, rate, v[0], v[1] / 100f),
                new Setting("Voices", 2, 10, 1, 5, ""), percent("Spread", 50)),
        ROBOT("Robot", "A metallic voice. Higher tones sound more like an alien.", (in, rate, v) -> Filters.ring(in, rate, v[0], v[1] / 100f),
                new Setting("Tone", 20, 800, 10, 60, " Hz"), percent("Strength", 100)),
        BITS("8-Bit", "Like in a very old game.", (in, rate, v) -> Filters.crush(in, rate, v[0] / 100f), percent("Strength", 60)),
        RADIO("Radio", "Thin and scratchy, like a walkie-talkie.", (in, rate, v) -> Filters.radio(in, rate, v[0] / 100f, v[1] / 100f),
                percent("Strength", 60), percent("Noise", 20)),
        DISTORTION("Distortion", "Way too loud for the speakers.", (in, rate, v) -> Filters.distort(in, v[0] / 100f), percent("Strength", 60)),
        MUFFLED("Muffled", "Like behind a wall, or under water.", (in, rate, v) -> Filters.muffle(in, rate, v[0] / 100f), percent("Strength", 60)),
        BASS("Bass Boost", "Makes low tones louder.", (in, rate, v) -> Filters.bass(in, rate, v[0] / 100f), percent("Strength", 60)),
        WOBBLE("Wobble", "The pitch goes up and down.", (in, rate, v) -> Filters.wobble(in, rate, v[0], v[1] / 100f),
                new Setting("Speed", 1, 20, 1, 6, " Hz"), percent("Strength", 40)),
        TREMBLE("Tremble", "The volume goes up and down.", (in, rate, v) -> Filters.tremble(in, rate, v[0], v[1] / 100f),
                new Setting("Speed", 1, 30, 1, 8, " Hz"), percent("Strength", 80)),
        SLIDE("Slide", "The pitch changes from start to end.", (in, rate, v) -> Filters.slide(in, v[0], v[1]), semitones("Start", 7), semitones("End", -7)),
        SPEED("Speed", "Faster or slower, with the same pitch.", (in, rate, v) -> Filters.stretchTime(in, rate, 100.0 / v[0]),
                new Setting("Speed", 40, 300, 10, 150, "%")),
        TAPE("Tape", "Higher is also shorter, and lower is longer.", (in, rate, v) -> Filters.tape(in, v[0]), semitones("Pitch", 5)),
        STUTTER("Stutter", "Gets stuck at the start.", (in, rate, v) -> Filters.stutter(in, rate, rate * v[0] / 1000, v[1]),
                new Setting("Length", 30, 400, 10, 100, " ms"), new Setting("Repeats", 1, 10, 1, 3, "")),
        REPEAT("Repeat", "Plays it several times.", (in, rate, v) -> Filters.repeat(in, rate, v[0], rate * v[1] / 1000),
                new Setting("Times", 2, 10, 1, 3, ""), new Setting("Break", 0, 1000, 50, 100, " ms")),
        FADE("Fade", "Starts and ends softly.", (in, rate, v) -> Filters.fade(in, v[0] / 100f, v[1] / 100f), percent("Start", 0), percent("End", 50)),
        CUT("Cut", "Takes something off the start and the end.", (in, rate, v) -> Filters.cut(in, rate, v[0] / 100f, v[1] / 100f), percent("Start", 0), percent("End", 25));

        public final String title, description;
        public final List<Setting> settings;
        private final Filter filter;

        Kind(String title, String description, Filter filter, Setting... settings) {
            this.title = title;
            this.description = description;
            this.filter = filter;
            this.settings = List.of(settings);
        }
    }

    /** What players can use until the host changes it. As a constant it would crash, because the kinds load this class before they exist. */
    public static Set<Kind> allowedByDefault() { return Set.of(Kind.PITCH, Kind.VOLUME); }

    /** Leaves out the ones of newer versions. */
    public static Set<Kind> kinds(Collection<String> names) {
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (Kind kind : Kind.values()) if (names.contains(kind.name())) kinds.add(kind);
        return kinds;
    }

    /** Nobody knows where these come from, so they can't be trusted. @return null if a newer version made it */
    public static Effect of(String kind, List<Integer> values) {
        for (Kind k : Kind.values()) {
            if (!k.name().equals(kind)) continue;
            Effect effect = of(k);
            for (int i = 0; i < Math.min(values.size(), k.settings.size()); i++)
                effect = effect.with(i, Math.clamp(values.get(i), k.settings.get(i).min, k.settings.get(i).max));
            return effect;
        }
        return null;
    }

    public static Effect of(Kind kind) { return new Effect(kind, kind.settings.stream().map(Setting::byDefault).toList()); }

    public Effect with(int setting, int value) {
        List<Integer> changed = new ArrayList<>(values);
        changed.set(setting, value);
        return new Effect(kind, List.copyOf(changed));
    }

    Pcm apply(Pcm in) { return new Pcm(in.rate(), kind.filter.apply(in.samples(), in.rate(), values.stream().mapToInt(Integer::intValue).toArray())); }
}
