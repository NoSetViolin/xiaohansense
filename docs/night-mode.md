# NightMode

Render → **Night Mode** (`night-mode`, alias `nightmode`) now defaults to **Aurora**:
a pink procedural sky, three animated aurora curtains, colored native skylight,
uneven neutral-white distance fog, thin flowing item contours with a full-surface luminous
crack network, and three drifting lights/trails around each held sword. The module itself
remains disabled by default. **Classic** retains the original blue-violet grading.
Neither mode changes server time, block-light levels or another module's saved settings.

## Source and adaptations

The sky curtain geometry, direction-space sky noise, item-mask/edge approach and
wisp motion/ribbon algorithms are adapted from Matr1ze/NeoRaven commit
`5206cbb161cba2cced9324e7aa773df403ab196d`. See
`src/main/resources/META-INF/licenses/NeoRaven-NightMode.md` for provenance.
Legacy GL calls are replaced by RenderPearl pipelines, explicit GLSL 330 inputs and
uniform blocks. No dependency on a shader-pack loader is added.

The final hand design follows the requested revision: **one physical pixel inward**,
animated two-color flow and a full-surface hairline crack network. There is no mask dilation,
blurred outline, broad glow or uniform surface fill. The procedural cracks use
separate projected item bounds for each hand; they are an artistic effect, not
material damage or texture-space geometry. Sword wisps remain independently optional.

## Controls

| Setting | Default | Meaning |
|---|---:|---|
| Mode | Aurora | Aurora or original Classic grading |
| Strength | 0.65 | Master effect strength |
| Custom sky | On | Replaces the Overworld sky; soft procedural cloud structure replaces vanilla block clouds |
| Sky color | 170, 122, 151 | Grey-pink base |
| Aurora color | 255, 128, 199 | Pink curtains, item contour and wisps |
| Second color | 228, 194, 255 | Pale-violet curtain tops and flowing item accent |
| Aurora brightness / speed | 1 / 1 | Curtain brightness and shared animation rate; zero speed freezes patterns |
| Skylight tint | 0.3 | Changes native skylight color, scaled by strength; zero disables tint |
| Aurora exposure | 0 | Independent exposure, leaving Classic settings intact |
| Item glow / glow strength | On / 0.75 | Persisted keys for the thin flowing contour and sparse cracks |
| Crack density | 1.5 | More thin flowing fractures; zero leaves only the contour |
| Sword wisps | On | Three staggered elliptical orbits with independent tilt, breathing and phase modulation |
| Trail lifetime | 0.35 s | Time-based fading, capped at 160 samples per light |
| Atmosphere fog | On | Neutral-white distance fog |
| Density / distance | 1.6 / 160 blocks | Exponential attenuation; distance capped by effective view distance |
| Start distance / variation | 0.15 / 0.65 | Clear near field and broad/fine density variation |
| Flow speed | 0.6 blocks/s | White fog drift; zero freezes it |

At >=10 chunks, default fog begins at 24 blocks and becomes strong near 136 blocks.
It preserves faint distant silhouettes and fades the horizon toward the same white.
Classic-only hue, exposure, tint and sky-darkness values remain saved and are hidden
in Aurora mode. New mode defaults to Aurora even for older configs without that key.

## Rendering and lifetime

- A native sky-pass hook draws a deep violet zenith, sparse direction-anchored stars
  and 3 × 56-column pink curtains before terrain and transparency. Each curtain
  uses shared columns and a single soft lower edge. Drifting folds vary filament
  density, and screen derivatives suppress aliasing on the finest strands.
- The native lightmap extractor rebuilds untinted values before applying skylight
  chromatic adaptation. Block-light tint, ambient darkness and light levels remain
  native. This is approximate environment lighting, not directional aurora shadows.
- World postprocessing still uses one color copy and one combined exposure/white-fog
  pass before overlays and the hand depth clear. In Aurora mode, Classic full-screen
  color tint and sky darkening are disabled.
- The two periodic fog-noise octaves retain world anchoring, coordinate wrapping,
  reversed-Z handling and the exact world projection including view bob/nausea.
- Hand effects observe the actual prepared item vertex stream. Native hands draw
  once; captured item geometry is replayed into a native-resolution alpha/hand-ID
  mask with its own depth, then a single contour/crack-network pass is composited. Entity
  model submits (including arms) are excluded; baked items and special item models
  are supported. Map-specific/custom feature renderers outside these paths may not
  receive the effect.
- MotionBlur and NightMode share the vertex-observer entry point. Contours/wisps
  composite after hand MotionBlur, so they do not enter its temporal history.
- Wisps follow the visible projected bounds of the actual sword geometry. Three
  soft light heads and tapered trails of round light samples share one draw. They
  do not light nearby blocks, fly toward combat targets or render in third person.
- No production GPU readback, full-world rerender, global Bloom or temporal fog
  history. Buffers are lazy/reused and released on disable, world changes, resource
  reset and renderer close. Resize rebuilds dependent targets. Switches fade over
  about 0.3 seconds; trails clear on item/view changes and long frame gaps.
- Profiling sections: `meteor_night_mode`, `meteor_night_hand`.

## Compatibility boundaries

| Situation | Behavior |
|---|---|
| Overworld | Aurora sky, skylight tint, white fog and first-person item effects |
| Nether / End | Native skies/light; first-person item effects remain available |
| Underwater/lava/powder snow or sky-blocking effects | Native environmental fog, no additional white fog or aurora sky |
| NoRender fog | Additional white fog disabled |
| Fullbright | Its native brightness override remains authoritative |
| Xray | No Aurora sky or skylight override |
| Ambience custom sky | NightMode's enabled Aurora sky takes visual precedence without changing Ambience settings |
| Active Iris shader pack | Existing grading-only fallback; new sky/light/item effects disabled |
| No usable world depth | Exposure/grading fallback; no depth-dependent fog |

Screen-space fog still uses opaque scene depth behind some transparent surfaces;
it is not a material-aware volume. Shader-pack, Sodium, custom item-model and
transparency combinations require their own actual-game validation.

## Aurora verification

Build first with `./gradlew.bat build --offline`, then run
`./tools/check-night-mode.ps1`. This runs both the existing fog GPU suite and the
Aurora shader/motion suite, including exact thin-edge coverage, no halo outside the
mask, sparse cracks, animated flow, zero-strength identity and bounded trails.

Use `./tools/check-night-mode-startup.ps1` with the installed Minecraft/Java arguments
below and `-WorldSource <save> -AuroraCheck` for real Vulkan captures. The fixture
copies the save and verifies pink sky pixels, nearby white-block skylight changes,
localized hand contours, visible wisps and native mask transparency. It exercises
both MotionBlur modes, dual swords and bare hands. A runtime-only success is not
sufficient: image assertions must pass and `night-aurora-world.ok` must be written.

Add `-Benchmark` for a fixed-scene 1080p/1440p on/off comparison. Each case warms up
for 3 seconds and records 60 seconds. `night-aurora-performance.md` reports GPU
GameRenderer timestamps, CPU render wall times and frame interval median/P95.
These are real Vulkan scene measurements, not a cross-hardware guarantee.

The existing white-fog-only world fixture runs without `-AuroraCheck` in Classic mode.
The historical measurements below describe earlier grading/fog revisions.

## Sky-coordinate and continuous-trail correction

The previous sky integration used `MeshBuilder.vec3`, which automatically subtracts
the camera X/Z while `Utils.rendering3D` is true. Feeding unit sky directions into
that world-position API displaced the ribbons with player movement. The earlier
fixed-location directional test did not detect this bug.

Sky geometry now uses explicit local-coordinate writes, a translation-free camera
rotation, and homogeneous direction vertices (`w=0`) at far depth. Normal world
mesh writes keep their existing camera subtraction. The new fixture inspects the
actual uploaded sky-direction bounds and compares frozen-animation captures at:

- (0.5, 130, 0.5)
- (8192.5, 90, -6143.5)
- (-11999.5, 220, 9000.5)
- (250000.5, 130, -249999.5)
- (0.5, 512, 0.5)

All four moved captures passed: no pixel in the 142,800-pixel upper-sky comparison
region exceeded a total RGB difference of 3. Test-only camera locking isolates
paired captures from desktop mouse input. `night-aurora-movement.ok` records the
result, together with fast reversing turns and sword-swing captures.

## 26.4 正式版的极光与绕剑光点

三个光点围绕实际剑身投影运动，基础相位错开 120°。各自的椭圆长短轴、
倾角和角速度平滑变化。剑身快速移动时，光点按临界阻尼跟随，轨迹在
每秒 120 个采样时刻求值。更换物品、改变画面宽高比、切换视角或
两帧相隔超过 250 毫秒时清除旧轨迹。

拖尾沿路径叠加两层圆形光斑，按移动距离分配亮度。转向折返时，
旧轨迹提前淡出，静止时只保留光点。拖尾寿命仍由原设置控制，
高速挥剑时还有长度上限。轮廓、裂纹与光点在手部动态模糊之后合成。

GPU 回归覆盖直角转弯、折返、重合采样和尖刺边界。运动检查覆盖
15、30、60、144 FPS 的线性跟随、两个手位的轨迹间距及卡顿重置。

The final requested item design is a fracture network across the whole surface,
with a visible base line and brighter waves moving along it. Random cell exclusion
has been removed. Density still adjusts network spacing; zero leaves the contour.
Only the lines are colored, preserving material between them. The shader tests
verify fracture coverage and unfilled material in all four regions of a full mask.
Earlier sparse-crack descriptions and performance numbers below are historical.

## Forward-view aurora visibility revision

Lowered the three curtain rims to roughly 8–13 degrees above the horizon and
widened each arc to 155–170 degrees with overlapping soft ends. A shared rotation
keeps the azimuth coverage stable, and the ripple opacity no longer nearly vanishes.
Aurora-mode sky haze now fades out near 9 degrees instead of extending to roughly
24 degrees; Classic sky haze and opaque-terrain white fog keep their existing behavior.

Crack density defaults to 1.5, with more active fracture cells and unchanged hairline
width. The setting ranges from 0 (contour only) to 3. Geometry segment counts,
render-pass counts and the nine-cell fracture search are unchanged; wider aurora
coverage can still change fragment cost. Previous timings below are historical.

This revision passed 55 fog GPU assertions plus 26 Aurora GPU/motion assertions,
and the Vulkan world/lifecycle fixtures. A new default-fog test uses level pitch
at yaw 0, 90, 180 and 270 degrees, comparing brightness-zero sky references against
visible aurora. It requires at least 1,000 changed pixels in the forward upper sky;
the four captures measured 38,753 / 62,626 / 55,271 / 49,244 pixels, respectively.
Success is recorded in `night-aurora-visibility.ok`.

## Earlier thin-contour revision measurements

On the RTX 4070 SUPER, actual Vulkan captures passed the sky/light/item image
assertions. The standalone GPU suites passed **46 fog + 23 Aurora/motion assertions**.
The final contour uses one physical pixel and sparse flowing cracks, with independent
wisps. With a fixed 12-chunk test scene, 3 seconds warm-up and 60 seconds per case:

| Resolution | GPU off median | GPU on median | Median delta | GPU on P95 |
|---|---:|---:|---:|---:|
| 1920×1080 | 0.193 ms | 0.339 ms | 0.145 ms | 0.476 ms |
| 2560×1440 | 0.266 ms | 0.472 ms | 0.205 ms | 0.481 ms |

Deltas use unrounded values. Each case recorded over 7,100 frames. These timestamps
enclose GameRenderer.render; they exclude presentation. Frame intervals were
limited to about 8.35 ms by the 120 FPS cap. See
`build/reports/night-aurora-performance.md`. This measures this scene/device, not
dense builds or every resource pack. No installed mod or original save was changed.

The final Vulkan lifecycle run also passed special-item masks (trident/shield),
third-person cleanup, sword swings, native-resolution mask resize, disabled-resource
release and resource reload. The Classic white-fog world regression passed as well.

## Verification

Build with `./gradlew.bat build --offline`.

Run `./tools/check-night-mode.ps1` for real OpenGL compilation/linking and numerical
regressions using the shipped shaders. It checks the uniform layout, identity at
zero strength, color/alpha preservation, exposure, hue, warm highlight protection,
fog-free near field, distance attenuation, both reversed-depth conventions,
unsupported-depth fallback, deterministic uneven fog, periodic-coordinate seams,
world anchoring across camera motion, sky handling, UV orientation, and resize.
The test context is hidden and does not modify a Minecraft installation.

Run `./tools/check-night-mode.ps1 -BenchmarkSeconds 60` for each of disabled,
grading-only, and grading-plus-fog at 1920×1080 and 2560×1440. After warm-up, each
combination samples for 60 seconds. GPU timer queries include the color copy and
effect passes; the report is `build/reports/night-mode-gpu.md`. Inputs are a
synthetic distant plane, RGBA8 scene targets and D32F depth. These numbers do not
measure Minecraft frame time, render graph overhead, or compatibility. The
disabled timer baseline contains no draws.

### Original blue-fog measurements (2026-12-04, historical)

`build --offline` passed, and the new module/renderer/shader were verified in
`meteor-client-26.4-pre-3-local.jar`. The real GPU regression suite passed all
45 assertions on an NVIDIA GeForce RTX 4070 SUPER, driver 621.40.

Each synthetic timing below used 100 warm-up frames and 60 seconds of sampling:

| Resolution | Mode | GPU median | GPU P95 |
|---|---|---:|---:|
| 1920×1080 | Disabled timer baseline | 0.0010 ms | 0.0010 ms |
| 1920×1080 | Copy + grading | 0.0440 ms | 0.0471 ms |
| 1920×1080 | Copy + grading + fog | 0.0809 ms | 0.0819 ms |
| 2560×1440 | Disabled timer baseline | 0.0010 ms | 0.0010 ms |
| 2560×1440 | Copy + grading | 0.0748 ms | 0.0799 ms |
| 2560×1440 | Copy + grading + fog | 0.1372 ms | 0.1403 ms |

The user's existing Minecraft process remained running during this standalone
test. The new build was not installed into that running client. These measurements
meet the shader microbenchmark target on this GPU, not the full in-game acceptance
criteria or a lower-end hardware guarantee.

### Startup regression and fix (2026-12-04)

The first build crashed during `MeteorRenderPipelines` initialization because
`new ColorTargetState(null)` selects a constructor that calls `Optional.of`.
Both NightMode passes now use `ColorTargetState.DEFAULT`: no blending, all RGBA
channels writable. The earlier standalone OpenGL checks did not execute this
Java/Fabric initialization path.

The fixed jar passed an isolated Minecraft 26.4-pre-3 / Fabric 0.20.1 / Java 25
startup on the Vulkan backend. The test loads the actual mod with its mixins,
checks both passes' color-target states and compiles both pipelines using the
game's active backend, then shuts down normally.

To repeat with a complete installed Fabric version:

```powershell
./tools/check-night-mode-startup.ps1 `
    -MinecraftHome 'D:/PCL2CE/.minecraft' `
    -Version '26.4.1-Fabric_0.20.1' `
    -JavaHome 'C:/Program Files/Zulu/zulu-25'
```

The script prints the test PID and unique run directory under
`build/night-mode-startup/`. Success requires `night-mode-startup.ok` in that
directory and normal shutdown; merely launching the process is not a pass.
Inspect `stdout.log`, `stderr.log` and any crash reports on failure. It copies
the built jar and installed Fabric API into the isolated run, uses a synthetic
offline identity, and shares only installed libraries/assets. Offline Realms
authentication errors are expected. It does not replace the user's mod or load
their worlds. The fixture is test-only and is not included in the shipped jar.

### White-fog world regression

The white-fog revision also passes 46 standalone GPU assertions. To exercise the
actual Vulkan world render, add `-WorldSource <path-to-a-saved-world>` to the startup
script. It copies that world into a unique test directory, then builds controlled
white-concrete targets at 16, 80 and 160 blocks in the **copy**. It never edits the
source save. The fixture captures grading-only, default white fog, and dense fog,
and reads depth before the hand pass clears it.

Success requires `night-mode-world-capture.ok` with a PASS result and normal
shutdown. Pixel assertions require unchanged near-field color, visibly whiter
mid-distance geometry, and nearly neutral, dense white fog on distant geometry.
Actual 854×480 Vulkan captures on the RTX 4070 SUPER gave:

| Target distance | Grading only (RGB) | Default white fog (RGB) |
|---|---|---|
| ~16 blocks | 100, 103, 112 | 100, 103, 112 |
| ~80 blocks | 101, 106, 117 | 150, 155, 163 |
| ~160 blocks | 104, 109, 122 | 202, 207, 213 |

The far target's sampled depth reconstructed to 159.5 blocks, matching its actual
distance from the camera. This distinguishes actual world rendering from merely
compiling the shader. Natural-scene aesthetics and the broader compatibility
matrix below still need separate coverage.

The white-fog revision was also remeasured with 100 warm-up frames and **10 seconds
per mode**, using the current fog defaults. Copy + grading + fog on the RTX 4070
SUPER measured 0.0727 ms median / 0.0737 ms P95 at 1080p, and 0.1249 ms median /
0.1290 ms P95 at 1440p. These are standalone OpenGL shader timings, not Vulkan
world frame timings or a controlled before/after performance comparison. The
effect still uses the same two passes and no extra production readbacks.

### In-game acceptance still required

- Compare plains, forests, builds and mountains at fixed camera positions.
  White blocks must retain detail, warm lights their hue, and nearby players
  their readability; distant fog should have broad, soft density variation.
- Walk/fly/turn/zoom with view bob and hurt bob, cross large world coordinates,
  and inspect leaf edges, glass, water, clouds and the horizon for artifacts.
- Toggle repeatedly, change dimensions, resize, reload resources, leave/rejoin
  worlds and verify settings persistence and release of transient resources.
- Check vanilla and Sodium, then the grading-only Iris shader-pack fallback;
  verify No Render, Fullbright, Ambience, HUD and ESP combinations.
- At fixed resolution, view distance and world scene, warm up and capture 60
  seconds per mode, reporting median/P95 frame times and GPU times if available.
  The 1080p optimization target is about 1 ms incremental GPU time; this is a
  target, not a cross-device guarantee.
