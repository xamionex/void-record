# Void Record

A Minecraft mod (Fabric, **Minecraft 26.4.1**) where the world starts out silent and you and your friends make all of its sounds with your microphones.

It's the counterpart of [Void Paint](https://github.com/xamionex/void-paint), where you paint the world, and both work together.

![Recording the sound of a pig, with the original on the left and the imitation on the right](screenshots/recorder.png)

The first time you hear something that nobody has recorded yet, the recorder opens. Listen to the original, press **Record** and make the sound yourself. Buzzing, silence and clicks before and after it are cut off, and noise is taken out. Once it's close enough to the original, press **Complete**, and that's how it sounds for everyone. When several of you hear it, the one who is closest to it gets to record it. While you record something, nobody else can record the same sound, and the others see **\<Voicing>** above your name.

![Recording a cow](screenshots/recording.png)

Many sounds have several variants. **Variant** switches between them, and you can match any of them. **New Effect** on the right puts effects on your recording. Everyone can use Pitch and Volume, and the host can allow 20 more, like Echo, Robot, Demon and Radio. Each one has its own settings. They work one after the other, and you can add the same one more than once. In small windows, the **Effects** button switches between them and the original. The game makes most sounds a bit higher or lower every time, and babies much higher. If the host allows it, you can turn **Game Effects** off to always hear your recording the way you made it. While they're on, there is a second waveform below the button. The **Play** next to it plays your recording like in the game, with a different pitch every time and as loud as the game plays it right next to you. **Later** closes the recorder and leaves the sound for another time. **Let someone else do this** leaves it to the others: you can't record that sound for 2 minutes, and if the rest of a mob would come next, neither can you record that.

The score compares how the loudness and the tones change over time, and how long both sounds are. It can't tell whether something is a good imitation the way a person can, so if it's too strict for you, lower **Required Match**. At 0% there's no score, and everything counts.

## Do-over Sounds

![The list of all recorded sounds](screenshots/do-over.png)

Open the pause menu and click **Do-over Sounds**. You can listen to every recording there and make it again. **Sound Settings** changes the effects of a finished recording for everyone, as often as you like, because they are saved separately from your voice. If the host allows it, you can also turn **Game Effects** on or off there. The button at the bottom also shows the sounds you heard but didn't record, or all sounds of the game, and **Sort** switches between the newest ones first and their names.

## Options

![The options](screenshots/options.png)

They're next to the list of sounds, and in [Mod Menu](https://modrinth.com/mod/modmenu).

These are only for you:

- **Microphone** and **Microphone Boost**. **Record a Test** records up to 10 seconds that nobody else hears, and **Play Back** plays them the way they would sound in the game.
- **Run Setup Again**: opens the setup from the first start.
- **Clean-up**: what is taken out of your recordings.
- **Mute Voice Chat While Recording** (on): others can't hear your attempts in [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat). You're never muted there, so it can't stay muted by accident.
- **Quiet Game While Recording** (on): your microphone can't pick up the game from your speakers.
- **Countdown** (off): counts down from 3 before it starts to record.

![The setup, playing back a test](screenshots/setup.png)

These are for everyone in the world. Only the host and operators can change them, here or with `/voidrecord option`:

- **Required Match** (40%): how close a recording has to be to the original.
- **Record** (Sounds Near You): which sounds open the recorder. The others are **Sounds You Can See** and **Only Your Own Actions**.
- **Near Means** (16 blocks): how far away those sounds can be.
- **Break Between Sounds** (5 seconds): how long the recorder stays closed after each sound. New sounds stay silent during that time, and ask the next time you hear them.
- **Invulnerable While Recording** (on): players can't be hurt while they have the recorder open.
- **Silence Unrecorded Sounds** (on): turn it off to hear the normal sounds until someone records them.
- **Music, Discs and Menus** (off): whether those have to be recorded too.
- **Voice All Mob Noises When Hearing It** (off): when a mob opens the recorder, all of its other noises follow right after each other, for the same player. **Later** skips the rest of them for now. It's only for mobs, not for blocks.
- **Sounds Without an Original** (off): some sounds of the game are silent, so there is nothing to imitate. Turn it on to let the recorder open for them too. You can always record them from the list of sounds.
- **Only Do-over Your Own Sounds** (on): only the player who recorded a sound can record it again or change its **Sound Settings**. Recordings from Sound Mimic count for everyone.

The **Allowed Effects & Using Game Effects** tab next to them is also for everyone in the world:

- **Game Effects are used by default** (on): the game makes most sounds a bit higher or lower every time, and babies much higher. When off, recordings always have the pitch they were made with.
- **Game Effects can be toggled** (off): players can turn them on or off for each recording. When off, all recordings use the default.
- **Allowed effects** (Pitch and Volume): what players can put on their recordings. Click **Add Effect**, select as many as you like and click **Add All Selected**, or allow everything with **Add All**. Finished recordings keep the effects they have.

## Recordings of other worlds

The host can bring over the recordings of another world: open **Do-over Sounds**, click **Import Recordings** and choose the world they're from. They keep their **Sound Settings** and who made them. Sounds that are recorded already stay as they are, and the other world keeps its recordings. On a server, copy the `voidrecord` folder of the other world into the folder of the server's world first, and call it `voidrecord_import`.

This also works for recordings that were made with Sound Mimic. Those are cleaned up too, unless you turn that off. On a server, put the `soundmimic` folder in the folder of its world. Remove Sound Mimic afterwards, because both mods would replace the same sounds.

## How to install

1. Install [Fabric](https://fabricmc.net/use/) for **Minecraft 26.4.1**.
2. Put these two jars in your `.minecraft/mods` folder:
   - **`void-record-1.8.0+26.4.1.jar`** from the [latest release](../../releases/latest)
   - [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=26.4.1) for 26.4.1
3. Start Minecraft with the **Fabric 26.4.1** profile. A setup opens on the title screen once, where you can choose and test your microphone. The program argument `--skip-onboarding` turns it off.

To play together, the server or host and everyone who wants to hear the recordings need the mod. Players without it can still join, and hear the normal sounds.

Recordings are saved in the folder `voidrecord` of the world, as normal WAV files.
