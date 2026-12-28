## Commands and loaders

- `ChromaCommand.build` and `Subcommand.attach` are generic because Fabric and NeoForge supply different command sources. Register subcommands before joining a world, when the loaders build the command.
- `ChromaCommand.parse` gives block IDs precedence over hex colours unless a leading `#` forces a colour. `TargetArgument` accepts one word that is a colour or an existing block, since a greedy string also accepts every subcommand and Minecraft logs each clash on joining a world.
- `ChromaStudioClient.openWindowSoon` opens the window on the next tick so chat can close or Axiom can finish drawing.
- Wrap suggestion providers with `ChromaCommand.suggestions`. NeoForge 26.4 unwraps every client command suggestion on joining a world and disconnects on a plain lambda, and its server-forwarding type fails on the client.
- NeoForge deprecates worldless model methods, so `ClientPlatform` supplies an empty world for indexing.

## Settings and stores

- Give each `ModSettings` field a default and a group, with bounds for numeric settings. Field names double as file keys. Save after changes.
- Hold the `GradientStore` lock during its private `load` and `save` because `ChromaStudioApi` reads the store from other threads.
- Preserve unreadable store files, including files from newer versions. `SavedFile` moves them aside and `PaletteStore` reserves their names.
- `WorldEditPresetStore` has its own file so that resetting the settings can't delete the player's commands.

## Export

- Forgematica uses the `litematica` mod ID, and its placements belong on the client thread.
- `SchematicExporter` writes Litematica version 6, which newer versions can upgrade. Block order is x fastest, then z, then y.
- `SchematicExporter.writeNew` uses `CREATE_NEW` to avoid following a link or reusing a leftover file while retaining normal file permissions.
- `SchematicExporter.structure` omits gaps so loading an `.nbt` leaves those blocks alone.
- `HouseBuild` finds stairs, slabs, panes and doors by name so exports work before the index is ready, and it rejects a shape whose colour differs from the block, such as plank stairs for a log.
- `House.cast` treats seed 0 as the best cast without luck, so a palette first opens as the same house. `Palette.house` holds only the player's own choices and isn't in share strings, which versions before it couldn't read.
