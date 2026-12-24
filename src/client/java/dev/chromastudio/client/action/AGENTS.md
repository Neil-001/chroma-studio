## Clipboard and file dialogs

- Send text through `Clipboard.copy` and show refusals. Exceeding LWJGL's clipboard stack space crashes the game.
- `FileDialog` uses SDL extensions without dots, separated as in `png;jpg`. Keep path entry available when no dialog opens.
- SDL returns a null file list on error and an empty list on cancellation. Keep the `FileDialog` callback alive until it returns.

## Reading colours

- `Eyedropper.press` uses the pointer in Axiom's editor because Axiom hides the crosshair. It reads the clipboard back because the game logs refused writes and carries on.
- `ScreenPicker` reads the last frame, including its GUI, so hide overlays and wait for the frame to settle before picking. The main frame's `RGBA8_UNORM` rows run bottom to top.
- At screen edges the pointer can be off-centre in the loupe.
- Keep the reticle clear of sampled pixels. Skip preview reads over the previous frame's reticle or loupe. Bounds use the integer GUI scale for drawing and framebuffer ratio for reads, which can differ.
- `PaletteBlocks.tint` uses the player's location for biome ranges because they have no single tint.

## Capture and items

- In `Capture`, even the horizontal area can overflow a `long`. Bound the sides before multiplying them and the area before multiplying by height. Iterate by offset so a box ending at `Integer.MAX_VALUE` terminates.
- `Give.commandItem` skips components without a codec because commands can't set network-only components.
- `Dye` lists vanilla dyeable items by name because Minecraft 26.4 has no `dyeable` tag and the server doesn't send its `crafting_dye` recipes. Keep reading the tag for mods and data packs.

## Missing blocks

- `Substitutes` asks Minecraft's own data fixer for a renamed block first, and offers it even if it's creative-only. After that it goes by colour within the same shape, and by name only when no colour was saved.
- `PaletteBlocks.keepColours` saves each block's colour without biome tint so the palette can suggest a replacement in a game that lacks the block. Share strings leave it out because older versions couldn't read them. Missing blocks are only replaced in the dialog.

## Shade scroll

- `ShadeScroll` builds the ladder once around the held block and keeps it while that block or one of its rungs is in the slot, so scrolling back always returns to the start. `choices` lists the settings that rebuild it. `ShadeLadder` reuses the smooth gradient with the held block pinned.
- `ShadeScroll.refusal` leaves tools and renamed or filled items alone, because a swap replaces the whole stack. A plain shulker box is an ordinary block here.
- An operator's block is placed in the hotbar when the key is released, since each step in survival is a command. The default key is Z because Axiom opens its menu with Left Alt.
- Fabric's `MouseHandlerMixin` takes the wheel step before the game works out the next slot. Fabric API's hotbar scroll event comes after Axiom has already moved to its tool slot.

## Hotbar fill

- `HotbarFill.fill` plans against an inventory copy because operator commands execute later. `roomFor` mirrors `/give` stack order so Undo can find changed slots. Creative drops obey the game's drop throttler.
- Honour the confirmed `intoAxiom` choice even if Axiom hotbars become unavailable while the dialog is open.
- Refuse new fills while a partial fill has slots left to undo. Another fill would replace the undo record.
- `CommandReplies` can suppress a matching success reply to a command the player types during its reply window.
- `HotbarFill` records the Axiom hotbar number for Undo across swaps. Axiom Undo requires creative mode for immediate readback. Operators can undo ordinary fills through commands.

## Recipe viewers

- Let JEI load `JeiHook` and keep JEI types out of `RecipeViewers.jeiRuntime` so it can load without JEI.
- `RecipeViewers.Emi` uses reflection because EMI has no 26.4 release to compile against. This path has yet to run against EMI itself.
- `rei_version` stays on REI's 26.3 API because REI has no 26.4 release yet. `RecipeViewers` compiles against it unchanged, but `-Pviewer=rei` can't start a 26.4 client.
