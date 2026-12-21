---
name: depth-wallpaper
description: Turn a photo into a Tandroid Launcher preset wallpaper with a depth clock (photo → big clock → foreground cut-out). Use when the owner sends or pastes a picture to add as 预设壁纸, asks to 抠图 / 加一张壁纸 / 调时钟位置, or reports that a preset's cut-out or clock placement looks wrong.
---

# Depth wallpaper presets

A preset is three images plus one line of Kotlin. The launcher draws the photo, then the big clock,
then the cut-out, so whatever is in the cut-out covers the clock. The whole job is deciding what
goes in front of the clock and where the clock sits, then checking it on a screen.

```
app/src/main/res/drawable-nodpi/bg_presetN.webp        1920×1080 photo
app/src/main/res/drawable-nodpi/bg_presetN_fg.webp     same size, alpha: the part in front of the clock
app/src/main/res/drawable-nodpi/bg_presetN_thumb.webp  384×216, for the 背景 panel
data/Wallpaper.kt   Preset("id", "名字", bg, fg, thumb, clockX, clockY, Color.White, clockShadow = …)
CREDITS.md          one line under 预设背景
```

`clockX`, `clockY` are the centre of the clock block (date line + digits) as fractions of the screen.
The digits are 24 % of the screen height and about a third of its width.

## 1. Get the picture as a file

- **Unsplash link** (`https://images.unsplash.com/photo-…`): the image CDN is open, fetch it with
  `curl -A "Tandroid-Launcher" "<url without the size>?q=85&w=2744&auto=format&fit=crop"`.
- **Never script unsplash.com itself** (search, photo pages, download links): it answers with a bot
  check, and bypassing bot checks is against this project's rules. The owner picks photos in his
  browser.
- **Picture pasted into the chat**: it has no URL, but the session keeps it. Newer pastes land in
  `/private/tmp/claude-*/-Users-…-Tandroid-Lanucher/<session>/images/N.webp`; older ones are base64
  `"type":"image"` attachments in `~/.claude/projects/-Users-…-Tandroid-Lanucher/<session>.jsonl`
  (walk the JSON, decode `source.data`). They are 2000 px wide, which is enough.
- No licence check is wanted beyond "it came from Unsplash": the owner decided logos and people in
  street photos are fine for this non-commercial project. Don't raise it again.

Work in a scratch folder. `sips` and `cwebp` / `dwebp` are on the Mac; Python has no imaging
libraries, which is why the tools are Swift.

## 2. Build the tools (once per session)

```bash
mkdir -p build/wp && for t in cut_sky cut_key cut_matte cut_soften preview_clock; do swiftc -O tools/$t.swift -o build/wp/$t; done
```

`build/` is git-ignored. Each source file starts with a `// usage:` line.

## 3. Crop to 1920×1080

Crop to 16:9 first, then scale. Keep the sky: anchor the crop at the top unless the subject would
lose its base.

```bash
sips -s format png -c <W*9/16> <W> --cropOffset <fromTop> 0 src.jpg --out crop.png && sips -z 1080 1920 crop.png --out bg.png
```

## 4. Decide what stands in front of the clock, then pick the tool

Look at the picture and answer two questions: where is there room for a clock a third of the screen
wide, and what should poke in front of it? A thin tall thing (tower, spire, peak) crossing a digit is
the effect to aim for. Far hills, sea and sky are background even if they are dark.

| Picture | Tool | Why |
| --- | --- | --- |
| Lit subject on a night sky (东京塔, 冰谷) | `cut_matte … bright` | alpha follows brightness, edges fade, glow stays behind |
| Dark land against a light sky | `cut_matte … dark` | same idea, inverted |
| Daylight, clear sky, sharp skyline (雪峰, 沙丘, Osaka) | `cut_sky` then `cut_soften` | grows the sky from the top edge |
| Sea in the middle of the frame (镰仓) | `cut_key` | keys out blue water and a pale sky band |
| Only the near part should be in front (小镇) | `cut_sky` with loose tolerances, then `cut_soften` | loose growth eats sea and far hills, the near town survives |
| Open sky narrower than the clock (涩谷) | none: use the empty `bg_preset10_fg` | the clock stays in front |

```bash
build/wp/cut_matte bg.png fg.png <solidY> [lo=18] [hi=60] [bright|dark] [minY=0] [pct]
build/wp/cut_sky   bg.png hard.png [localTol=7] [gradMax=26] [modelTol=38] - [jump=0]
build/wp/cut_soften bg.png hard.png fg.png [radius=2]
build/wp/cut_key   bg.png fg.png [blueBy=14] [skyBand=0.2]
```

What the knobs do, and the failures seen so far:

- `cut_matte` `solidY`: everything below this fraction is kept whole. Put it just under where the
  clock's bottom edge will be. `lo`/`hi`: how much brighter (or darker) than that row's sky a pixel
  must be to start / finish becoming opaque; raise both when glow or haze leaks in (东京塔 needed
  30 / 90). `minY` keeps dark clouds at the top out of a `dark` matte.
- `cut_sky` stops at anything that crosses the sky. Overhead wires cut the sky in two: give `jump`
  (8-14) so it steps over thin things. A sky share printed far above what you see means it leaked
  into the subject (lower the three tolerances); a kept blob of cloud or glow means the opposite.
- `cut_sky` alone leaves stair-stepped edges that look wrong on a TV. Always run `cut_soften` after
  it. The owner rejected a hard-edged 东京塔 for exactly this.
- A hard cut-out that keeps a glow or halo around a tower swallows the clock's colon. If the subject
  is lit and the sky dark, don't fight `cut_sky`, use `cut_matte`.

## 5. Place the clock on the Mac before touching the emulator

```bash
build/wp/preview_clock bg.png fg.png <cx> <cy> out.png 09:48
```

It draws what the launcher draws (Helvetica stands in for Roboto, so widths are close, not exact).
Try two or three positions in parallel and look at them. Rules that came out of the owner's reviews:

- All four digits readable. A digit may lose an edge to the subject, not half of itself. Check a
  wide time (`09:48`) and a narrow one (`11:11`).
- Nothing in the top 12 % of the screen: that band is the nav bar. A centred clock wants
  `cy ≳ 0.26`; one on the left sits under the Home pill and needs more. He flagged a clock whose
  date line was level with the pill.
- The bottom third is tiles. The clock lives in the top half.
- If the sky only exists at the very top (湖畔), accept a high clock rather than a hidden one.

## 6. Encode and register

```bash
cwebp -quiet -q 76 -m 6 bg.png -o app/src/main/res/drawable-nodpi/bg_presetN.webp
cwebp -quiet -q 80 -m 6 -alpha_q 100 fg.png -o app/src/main/res/drawable-nodpi/bg_presetN_fg.webp
sips -z 216 384 bg.png --out thumb.png && cwebp -quiet -q 82 thumb.png -o app/src/main/res/drawable-nodpi/bg_presetN_thumb.webp
```

A preset costs 0.4-0.8 MB of APK. Then add the `Preset(...)` line in `data/Wallpaper.kt` (order there is
the order in the panel; the first one is the default), `clockShadow = false` on dark night skies,
and the source in `CREDITS.md`. Names are short and Chinese unless he gives one (he asked for
"Osaka" in English and renamed 五渔村 to 小镇). Replacing a preset: reuse its asset number and give
the entry a new id.

## 7. Check on the emulator

The Mac preview is for placing; the emulator is the proof.

- The owner uses the `Television_1080p` emulator himself. Take a screenshot before sending any
  input, say that you are taking it over, and don't "repair" state you didn't set.
- Install the release build, open 控制中心 → 背景, and move with the D-pad, not blind taps (scroll
  positions vary): from the first row, `DPAD_DOWN` × 7 reaches the first thumbnail row (with a
  preset active and 显示时间 on; fewer rows otherwise, so look at a screenshot first), each further
  press is one row of two, `DPAD_RIGHT` picks the right-hand one, `DPAD_CENTER` selects. The panel
  stays open; `BACK` twice returns home.
- Screenshot the home screen and look at it at full size around the clock. He uses different clock
  styles (双线, 窄体), which change digit widths: what passed in the preview can still hide a digit.
- Put the emulator back on the preset he had selected.

## 8. Hand over

State what was checked on screen and what was only previewed. Releases go out as one chained
command (commit, push, build, legacy merge, both `gh release create`), see the memory note
`one-aggregated-command` and the release flow in `CLAUDE.md`.
