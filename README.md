# KTracker

A music tracker for the Sony Ericsson K800i. Plays and edits MOD, XM, S3M and IT, saves XM, MOD, WAV and M4A.

By June (SerbianKnifeFight), MIT licence.

## Installing

Copy KTracker.jar to the phone and open it in the file manager. Songs go into other/KTracker on the memory card, or anywhere else.

It should run on every phone with MIDP 2.0 and CLDC 1.1. Phones that don't let Java see their files get a storage inside the app, and songs can be downloaded into it (file list, Menu, Get from the web).

## Keys

Player

| Key | |
|---|---|
| Fire | play, stop |
| Left, right | position |
| Volume keys, 2 and 8 | volume |
| 1, 3 | previous, next song in the folder |
| 4, 6 | choose a channel |
| 5, 0 | mute, solo |
| * | next view |
| # | shuffle |

Pattern editor

| Key | |
|---|---|
| 1 to 9, *, 0, # | C to B, hold for the next octave |
| 0 to 9 in the other columns | hex digits, hold 1 to 6 for A to F |
| C | clear |
| Volume keys | octave |
| Fire | play the pattern, stop. On the effect column: list of effects |

Block functions, undo, pattern length and so on are in the menu.

If the sound stutters: Menu, Sound settings, lower the sample rate first, then raise the buffer.

## Building

Needs JDK 8 (newer ones can't compile for Java 1.3), ProGuard 7, Python 3 and bash.

    JDK8=/path/to/jdk8 PROGUARD=/path/to/proguard ./build.sh

- `src/ktracker`: the tracker. Loader reads the modules, Replayer plays them, Save writes them, the *View classes are the screens.
- `src/ktracker/lib`: UI, files, sound output, AAC encoder.
- `lib/api.jar`: CLDC, MIDP and JSR-75 signatures for the compiler, no code. Made from MicroEmulator (LGPL 2.1 or Apache 2.0) and FreeJ2ME-Plus (GPL 3), so it isn't under the MIT licence. The API jars of the Sun WTK or the Sony Ericsson SDK work too.
- `check.py`: looks for calls in the finished JAR that the phone doesn't have.

## Not supported

IT filters, AdLib instruments in S3M files.
