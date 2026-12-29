## State and matching

- Keep `MatchState` and `GradientTab.stepsOnShow` on the client thread. Axiom needs the steps after the window closes. Read candidate colours and world tints before handing a solve to a worker.
- Call `MatchState.follow` before building controls. Settings can change without notifying the tab, and an index rebuild replaces block entries. Record recent colours when the player finishes a pick so a drag adds one colour.
- Preserve focus, cursor position and typed text when filtering. In `PalettesTab`, loading a palette fires field responders and must leave it clean. Keep notes and tags unbounded so editing an imported palette preserves its text.
- `GradientTab.restore` keeps saved blocks across settings changes. Resolve pins and steps from one index build, retry across a rebuild and solve if a saved block is missing. Include exact pinned states even outside the filters. The quality thresholds assume OKLab ΔE.
- Pinning skips `Tab.closed`, so `GradientTab` must also clear a held stop on reopening.
- `MatchFilters` excludes invisible models because their item textures would count as block colours. Block entity models have a separate filter. The chroma slider's upper limit means unrestricted because some textures exceed its range.
- `MatchFilters` decides which blocks the tabs and the shade scroll may pick. Gradient, Generate, Image, Mixes and `ShadeScroll` must offer exactly what Match lists, so improve picks through its defaults in `ModSettings` and never with a rule of their own. `shapedLike` swaps in the held block's kind so scrolling keeps the shape.

## Layout and input

- Keep two result rows visible under the Match filter panel when space permits. At minimum size, drop cycler labels before wrapping a row. Pinned drawing can stop while F1 hides the HUD, so `MatchTab.renderPinned` must preserve the open panel.
- Use a specific face for `MatchTab`'s biome swatches. `Entry.layers` rejects `Face.ANY`.
- Keep dialog controls under the pointer when options or status text change. `PaletteDialogs.Axiom` needs room for either script mode. With Axiom installed, the Hotbar dialog reserves room for fills with and without Axiom hotbars and for a wrapped warning.
- `PanelTab` must let a click in one widget group end typing in the other. To restore field focus after a button click, defer it a tick because the game focuses the button after its action runs.

## Saving and exporting

- Only commit a preview the player has seen. `PaletteDialogs.Generate` keeps the seed used for the drawn preview. Image matching discards stale reads and matches again on the client thread when the candidate pool changes. Both dialogs must select an entry allowed by the current filters, even when an excluded state of the same block is closer.
- `PaletteDialogs.Hotbar` waits for the rebuilt dialog to draw before accepting Fill. A queued click could confirm an unseen change. `PaletteDialogs.Confirm` focuses Cancel so Enter can't delete or overwrite by accident.
- `SavedGradients` captures the gradient when replace confirmation opens, since another tab can change it. Keep the typed name on cancellation and rename the loaded gradient only after a successful write.
- Axiom's Import Schematic reads `.litematic` and rejects `.nbt`. `WorldEditDialog` strips one slash because chat consumes the command slash. Region commands keep a second slash, but brush commands such as `/br` have only one.
- Every WorldEdit command has exactly one pattern, generated from the open palette. Storing finished commands or text without a pattern is out of scope. `WorldEditDialog` shows the Replace field only for the preset equal to `WorldEditPreset.REPLACE`, so built-in commands can't be renamed.
- `DioramaPanel` and the exporter share filtered entries, arrangement and seed so the default export matches the preview. Reroll in the export dialog changes only the export.

## Drawing

- `DioramaPip` looks from the north, where x runs right to left. `DioramaPanel` mirrors flat arrangements so both views match, but a house keeps its real order because its stairs and doors have a direction.
- `DioramaPip.draw` flushes the GUI first, then clears depth inside its scissor so the wall's blocks hide each other and nothing drawn earlier hides them. It flushes again before restoring the projection. Without perspective the wall sits behind the GUI's plane so the caption drawn afterwards shows. `DioramaPip.lens` is an off-centre frustum about the wall's middle and undoes the GUI's view matrix.
- With Fabulous graphics, `renderBlock` puts translucent blocks on `Sheets.translucentItemSheet`, whose framebuffer the game has already composited before the screen draws. `DioramaPip.draw` swaps it for `translucentCullBlockSheet`, as the game's own GUI items do.
- Keep the diorama's scale fixed while turning and allow room for perspective at the near end. Use `Lighting.setupForFlatItems` because 3D item lighting leaves the front dark. Both views need the flat texture for legend swatches.
- 1.21.1 holds text back until the frame ends and draws block icons in front of flat colour. `PanelTab.render` flushes the tab before its dialog and draws the dialog at `DIALOG_Z`, past the tab's icons at about 160 and short of tooltips at 400.
- 1.21.1 draws shadowed text 0.03 in front of flat colour, so `WorldEditDialog.draw` lifts a dragged preset to cover the labels under it.
- 1.21.1's `EditBox` always inverts selected text, so the paste field in `PaletteDialogs` keeps that where 1.21.11 turns it off.
- `PaletteDialogs.Image` draws the thumbnail with fills because `Dialog` has no close hook to release a texture.
- `ExploreTab` lets points slide off the left edge as hue wraps. Limit the margin to half the hidden arc so it can't pull a visible hue off the plot. Leave room beside the tooltip for the icon because Minecraft draws tooltips after the frame.
- `Thumbnails.draw` displays pixels at or above the alpha cutoff at full opacity so glass on a dark list matches its ranked colour.
