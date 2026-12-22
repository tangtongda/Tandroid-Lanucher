---
name: ui-sounds
description: Make or change Tandroid Launcher's interface sounds (focus move, select, menu). They are synthesized by tools/make_sounds.py, not samples. Use when the owner asks for a new sound, says a sound is too loud / too high / too sharp / too dull, wants a part of the UI to sound different (音效, 提示音, 声音太尖, 换个声音), or when adding a new focusable screen that should make a sound.
---

# Interface sounds

All sounds are original, generated from sine partials + envelope + a small noise reverb by
`tools/make_sounds.py`. No samples, nothing downloaded, so there is nothing to credit.

```
tools/make_sounds.py                 the synthesizer; one save("…wav", …) per sound
app/src/main/res/raw/ui_*.wav        its output, mono 16-bit 44.1 kHz (kept from shrinking by res/raw/keep.xml: @raw/ui_*)
ui/UiSounds.kt                       SoundPool, loads each wav, decides when to play
```

| File | Where | Sound |
|---|---|---|
| `ui_nav_h.wav` | home tiles / nav bar, left-right | soft glassy tick, A4 |
| `ui_nav_v.wav` | same, up-down | same, G4 |
| `ui_select.wav` | OK on tiles, nav tabs, store cards, dropping a moved tile | C4 → G4 two-note pop |
| `ui_menu_h.wav` | menu dialogs, left-right | soft-mallet marimba, G3, quiet (peak 0.3) |
| `ui_menu_v.wav` | menu dialogs, up-down | round sine "bop", E3, quiet (peak 0.3) |

The owner's taste so far: soft, mid-low, warm; nothing high or clicky (G6 and B5 ticks were rejected
as too high). Menus must sound different from the home screen, lower and quieter. History of the menu sound
(2026-12-22): a low piano note was rejected (sharp even at C3: hammer noise, upper partials), then a
synth bass (not pleasant, too loud). He then picked marimba + bop out of six candidates, asking for
"响度更低，更悦耳". What worked: plain decaying sines, slow attack, no noise, peak 0.3.

**Don't guess twice.** When a sound is rejected, or for any new sound, make 4–6 candidates as wavs in
`build/sounds/` (git-ignored), play them with `afplay`, list them in a table with one line each, and
let the owner pick by number. Then move the winner into `make_sounds.py`.

## 1. Run the script

There's no numpy on the Mac's system Python. Use a throwaway venv in the scratchpad, not the project:

```bash
python3 -m venv <scratchpad>/venv && <scratchpad>/venv/bin/pip -q install numpy
<scratchpad>/venv/bin/python tools/make_sounds.py
```

The script rewrites **every** wav. A different numpy version changes the existing ones a little
(the reverb noise), so after changing one sound, put the others back:

```bash
git checkout app/src/main/res/raw/ui_nav_h.wav app/src/main/res/raw/ui_nav_v.wav …
```

Listen on the Mac with `afplay app/src/main/res/raw/ui_menu_h.wav`.

## 2. Shaping a sound

Building blocks in the script: `tone(freqs, dur, attack, decay, amps)`, `lowpass(x, cutoff)`,
`reverb(x, tail, decay, mix, bright)`, `finish(x, peak)`.

- **Pitch**: the base frequency. TV speakers roll off below ~150 Hz, so a low note (C3 = 131 Hz)
  needs strong 2nd–4th partials to be heard at all; the fundamental alone disappears on the A80J.
- **Dull / muffled** (沉闷): lower lowpass cutoff (1400 for the menu note), less reverb mix.
  **Brighter**: raise the cutoff, add a weak octave partial.
- **Pleasant and quiet** (`menu_note()`): one sine plus at most one weak partial that dies in
  20–60 ms, attack 4–10 ms, lowpass 1200–1800, peak 0.3. G3/E3 (196/165 Hz) sit above the TV
  speakers' roll-off, so they need no help from overtones.
- **Sharp / harsh**: comes from partials above ~1 kHz, inharmonic (stretched) partials and noise
  bursts (hammer, click). Remove those before touching the pitch.
- **Length**: focus sounds should be over in ~0.15 s of body; the tail is reverb. D-pad repeats are
  fast, long bodies smear into each other.
- **Loudness**: `finish(peak=…)` (0.5–0.55 now) plus the volume passed to `play()` in UiSounds
  (0.7–0.8). Keep new sounds level with the existing ones.

Document each new sound in the script's docstring list.

## 3. Wiring it up

In `UiSounds.kt`: an `Int` id, `p.load(app, R.raw.ui_x, 1)` in `ensure()`, a public function that
plays it. Rules already there, keep them:

- Respect the system switch `Settings.System.SOUND_EFFECTS_ENABLED` (done in `play()`).
- Focus sounds only after a real D-pad press: `onKey()` records the press, `focusMoved()` /
  `menuMoved()` (h / v by the last key's direction) play only within 400 ms of it, once per press. Focus moved by the app itself
  (screen opens, focus restored) stays silent.
- Home screen: the screen root feeds `UiSounds.onKey` from `onPreviewKeyEvent`; tiles and nav tabs
  call `focusMoved` from `onFocusChanged`.
- Menus are `Dialog`s, i.e. separate windows: the home screen's key hook never sees their keys. Put
  `Modifier.menuSound()` on the item's `Surface` modifier (before `touchClickable`); it records the
  key and plays the menu note on focus. A new menu or a new kind of button in one needs it too.
  Pages that live inside the home screen (Apps, Market, USB) are not menus.

## 4. Check

`./gradlew assembleRelease`, install on the emulator (look before taking it over, the owner uses it),
move around home and a menu. The emulator plays through the Mac, which flatters low notes: tell the
owner to judge the bass on the TV and adjust from his description.
