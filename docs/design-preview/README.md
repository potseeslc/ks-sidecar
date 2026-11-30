# Sidecar interaction study

Open `index.html` directly, or serve this directory on localhost. No dependencies, network requests, device access or credentials. All state is synthetic; the river illustration is original placeholder artwork.

This is a design proposal, not the deployed LVGL renderer. At desktop widths the screen is 480 × 480 CSS pixels; narrow windows scale it down. The navigation outside the bezel is a preview tool, not part of the firmware interface.

Included: tap-to-open clock; six targets on a three-by-three grid with a spanning Lights tile; light brightness/presets and Back navigation; edge-to-edge music with independent circular playback button; temporary voice overlay that restores the underlying screen. Xbox and room information are illustrative only.

Manual browser verification: clock opens controls; Lights opens submenu; Cozy changes brightness to 25%; music Pause becomes Play; closing voice overlay restores music; tapping artwork opens controls with light state preserved. Visually checked controls and brightness submenu. No firmware or device configuration was modified.

References: https://jtenniswood.github.io/espcontrol/screens/4848s040 and https://jtenniswood.github.io/espcontrol/features/media-cover-art for interaction patterns; https://github.com/firsttris/esphome-room-panel for dark tile/state hierarchy. Implementation and demo illustration are original; no upstream assets or source copied.

## First hardware adaptation

The firmware implements charcoal/amber navigation, a clock-only idle surface (tap for controls, hold for host management), full-screen artwork with circular play/pause, a named room chooser instead of page arrows, and a separate playback submenu retaining previous/next/volume controls. The actual Game Room has an on/off switch and no configured scene actions, so the hardware landing page shows Lights, Room, Music, Devices, Climate, and More rather than inventing the mockup's presets. Its existing plugin page configuration is unchanged. Dimmable configured lights still expose brightness; switches show only their available control.

Artwork currently expands the existing 240-square RGB565 payload to a 480-square PSRAM buffer. This preserves aspect ratio and transport bounds but does not add image detail. Native-resolution artwork remains a future improvement. The display consumes an additional 345600 bytes of PSRAM for this buffer. Voice priority and explicit paused-player navigation are covered by native policy tests; physical readability/touch acceptance remains a device check.

## Correction after physical review

The initial oversized Lights landing tile was rejected. The corrected firmware
uses ESPControl's compact equal 3x3 grid: 5px left/right and4px top/bottom margins,
10px gaps,26px corners,14px card content inset,Roboto22 labels at bottom,
MDI44 icons orRoboto Light44 numeric readings at top. Black background,
#313131 control surfaces,#212121 sensor surfaces,#FF8C00 active surfaces with
white text. Clock isRoboto Light120, rather than scaled Montserrat.

Six configured device cards remain in their existing order; Music, Playback and
Settings fill the final row. Submenus use equal-size Back/category tiles.
No synthetic scenes or device actions are added. Artwork button tint is sampled
from the artwork with a contrasting icon. Font notices live in firmware/assets/fonts.
The earlier HTML mockup is superseded and is not an exact firmware preview.
