## Export

- `ClipboardSize.MAX_BYTES` leaves room for other data on LWJGL's 64 KiB stack. An oversized UTF-8 clipboard write crashes the game.
- `LitematicBits` follows `LitematicaBitArray`, whose indices may straddle longs. Vanilla chunk sections pad each long.

## Hotbar

- Axiom writes may throw after taking effect or return without changing anything. `HotbarWrites` snapshots every slot first, verifies writes by reading back and includes the failed slot when rolling back. Report any slot whose restoration can't be confirmed.
- Avoid probe writes in `HotbarWrites`. They can send needless packets and save hotbars without detecting ignored writes. A mod can throw the same exception instance twice, which must not be suppressed onto itself.
- `CommandReplies` can suppress a matching success reply to a command the player types during its reply window.

## Text

- `LineBreaks` keeps spaces next to Chinese or Japanese characters inside a line, so a number stays with its counter in text such as "2 個のブロック". Korean spaces its words and uses the caller's wrapping.
- Each translation's base `Plural` key needs wording that fits every number other than one.
- Put longer suffixes first in `MaterialSets.SUFFIXES` when one ends in another.

## Palette cards

- `CodeStrip` keeps the palette in the picture's pixels because chat and forum sites strip metadata and recompress. Finder marks, a white margin and `PARITY` let it survive JPEG and halving. Cards already shared depend on `COLUMNS`, the scrambling, the block split and `CardText.COMMON`, so a change needs a new version byte that still reads the old one.
