# Void Record

A Fabric mod for **Minecraft 1.21 to 26.4.1**, including all releases in between.  
It's written by AI.  
The world starts out silent, and you and your friends make all of its sounds with your microphones.

It goes together with [Void Paint](https://www.curseforge.com/minecraft/mc-mods/void-paint), where you paint the world.  
You can use both at once or just one of them.

![Recording the sound of a pig, with the original on the left and the imitation on the right](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/recorder.png)

The recorder opens the first time you hear something that nobody has recorded yet.  
Listen to the original, press Record and make the sound yourself.  
The mod takes out noise and cuts off buzzing, clicks and silence before and after it.  
Once you're close enough to the original, press Complete, and everyone hears your version from then on.

The recorder has keys too: **Q** plays the original, **R** records, **F** plays your recording, and **V** plays it like in the game.

If several of you hear the same new sound, whoever is closest to it gets to record it.  
Nobody else can record it while you do, and they see **\<Voicing>** above your name.

If you don't feel like it, Later closes the recorder and leaves the sound for another time.  
Let someone else do this leaves it to the others, and you can't record it yourself for 2 minutes.  
When the other noises of a mob would come next, that counts for them too.

![Recording a cow](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/recording.png)

## Variants

Many sounds have several variants.  
The Variant button switches between them, and you can match whichever one you like.

## Effects

New Effect on the right adds an effect to your recording.  
Everyone can use Pitch and Volume, and the host can allow 20 more, like Echo, Robot, Demon and Radio.  
Each effect has its own settings, and you can add the same one more than once.  
If you add several, they work one after the other.  
In small windows, the Effects button switches between them and the original.

The game itself also makes most sounds a bit higher or lower every time, and much higher for babies.  
You can hear what that does to your recording with the Play button next to Game Effects.  
It uses a different pitch every time, and plays it as loud as if it were right next to you.  
If the host allows it, you can turn Game Effects off, and your recording always sounds the way you made it.

## The score

The score compares how the loudness and the tones change over time, and how long both sounds are.  
It can't judge an imitation the way a person can, so if it's too strict for you, lower **Required Match** in the options.  
At 0% there's no score, and everything counts.

## Tutorial

The first time you record something, the recorder asks if you want a short tutorial.  
If you skip it and change your mind, there's a button for it in the options.

![A step of the tutorial, which explains the original sound](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/tutorial.png)

## Do-over Sounds

![The list of all recorded sounds](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/do-over.png)

Do-over Sounds in the pause menu has a list of every recording, where you can listen to them and make them again.  
With the button at the bottom, the list also shows the sounds you heard but didn't record, or all sounds of the game.  
You can sort it by name or with the newest ones first.

Sound Settings changes the effects of a finished recording for everyone.  
The effects are saved separately from your voice, so you can do that as often as you like.  
If the host allows it, you can turn Game Effects on or off there too.

## Options

![The options](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/options.png)

You can open the options next to the list of sounds, or in [Mod Menu](https://www.curseforge.com/minecraft/mc-mods/modmenu).

These are only for you:

- **Style** (Minecraft) and **Theme** (Dark): how the screens of this mod look.  
  You can choose from Minecraft, Modern, Sleek, Glass, Retro, Neon and High Contrast.  
  Minecraft follows your resource packs, so it gets dark if you use a dark one.  
  All the others have a dark and a light theme.
- **Microphone** and **Microphone Boost**.  
  Record a Test records up to 10 seconds that nobody else hears, and Play Back plays them the way they would sound in the game.
- **Run Setup Again**: opens the setup from the first start.
- **Show Tutorial Again**: you get the tutorial again with the next sound you record.
- **Clean-up**: what is taken out of your recordings.
- **Mute Voice Chat While Recording** (on): others can't hear your attempts in [Simple Voice Chat](https://www.curseforge.com/minecraft/mc-mods/simple-voice-chat).  
  You're never muted there, so it can't stay muted by accident.
- **Quiet Game While Recording** (on): your microphone can't pick up the game from your speakers.
- **Countdown** (off): counts down from 3 before it starts to record.

![The setup, playing back a test](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/setup.png)

![Choosing a style on the second page of the setup](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/styles.png)

![The recorder in the Modern style](https://raw.githubusercontent.com/xamionex/void-record/refs/heads/main/screenshots/recorder-modern.png)

These are for everyone in the world.  
Only the host and operators can change them, here or with `/voidrecord option`:

- **Required Match** (40%): how close a recording has to be to the original.
- **Record** (Sounds Near You): which sounds open the recorder.  
  The others are **Sounds You Can See** and **Only Your Own Actions**.
- **Near Means** (16 blocks): how far away those sounds can be.
- **Break Between Sounds** (off): how long the recorder stays closed after each sound.  
  Without a break, the sounds that you heard while it was open come right after.  
  During a break, new sounds stay silent and ask the next time you hear them.
- **Invulnerable While Recording** (on): players can't be hurt while they have the recorder open.
- **Silence Unrecorded Sounds** (on): turn it off to hear the normal sounds until someone records them.
- **Music, Discs and Menus** (off): whether those have to be recorded too.
- **Voice All Mob Noises When Hearing It** (off): when a mob opens the recorder, the same player gets all of its other noises right after.  
  Later skips the rest of them for now.  
  Blocks don't do this.
- **Sounds Without an Original** (off): some sounds of the game are silent, so there's nothing to imitate.  
  Turn this on if you want the recorder to open for them too.  
  You can always record them from the list of sounds.
- **Only Do-over Your Own Sounds** (on): only the player who recorded a sound can record it again or change its **Sound Settings**.  
  Recordings from Sound Mimic count for everyone.

The options in the **Allowed Effects & Using Game Effects** tab are for everyone in the world too:

- **Game Effects are used by default** (on): the game makes most sounds a bit higher or lower every time, and babies much higher.  
  When off, recordings always have the pitch they were made with.
- **Game Effects can be toggled** (off): players can turn them on or off for each recording.  
  When off, all recordings use the default.
- **Allowed effects** (Pitch and Volume): what players can put on their recordings.  
  Click Add Effect, select as many as you like and click Add All Selected, or allow everything with Add All.  
  Finished recordings keep the effects they have.

## Recordings of other worlds

If you're the host, you can bring over the recordings of another world.  
Open Do-over Sounds, click Import Recordings and choose the world they're from.  
They keep their Sound Settings and who made them.  
Sounds you've already recorded here stay as they are, and the other world keeps its recordings.

On a server, copy the `voidrecord` folder of the other world into the folder of the server's world first, and call it `voidrecord_import`.

You can bring over recordings from Sound Mimic the same way.  
They're cleaned up too, unless you turn that off.  
On a server, put the `soundmimic` folder in the folder of its world.  
Remove Sound Mimic afterwards, because both mods would replace the same sounds.

## How to install

1. Install [Fabric](https://fabricmc.net/use/) for your version of Minecraft.  
   It can be any release from **1.21 to 26.4.1**.
2. Put these two jars in your `.minecraft/mods` folder:
   - **`void-record-*+*.jar`** from the [latest release](https://www.curseforge.com/minecraft/mc-mods/void-record/files).  
     There are several, so take the one for your version of Minecraft.
   - [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api/files) for your version of Minecraft
3. Start Minecraft with the **Fabric** profile.  
   The setup opens once on the title screen, where you can choose and test your microphone and then pick a style.  
   To turn it off, along with the tutorial, start the game with the program argument `--skip-onboarding`.

To play together, the server or host and everyone who wants to hear the recordings need the mod.  
Players without it can still join, but they hear the normal sounds.

Recordings are saved in the folder `voidrecord` of the world, as normal WAV files.
