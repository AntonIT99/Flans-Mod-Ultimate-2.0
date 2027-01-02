# Bundled pack indexes

A first launch used to work out two things for itself that cannot change in a
read-only pack: which legacy textures of different packs really differ, and where
the muzzles of every bundled model sit. On a full install that was most of the
time content loading took, and it was paid again after every mod update, because
both results are kept in `<game>/.flansmod-cache` and keyed on the content and
code they came from. The modules therefore ship both, measured once at build time.

Each index is read only for a preprocessed (bundled) pack and only where the run
computes the same inputs it was recorded with. A pack of the flan folder is
indexed and measured as before, and so is any bundled pack whose index no longer
fits: a mismatch costs the time it used to cost, it never loads the wrong data.

## Legacy texture index

`assets/flansmod/texture-index.json`, one per asset tree, holds the legacy
texture names of that tree with a signature of their pixels. It is written by
`generate<Module>TextureIndexes` straight into the module's packaged resources,
with the game's own indexing code, so a jar always carries an index of the
textures it ships and nothing is committed. The task reruns whenever a file below
`textures/armor`, `textures/gui` or `textures/skins` of the module changes.

## Muzzle measurements

Only driveables, AA guns and deployed guns are measured. A changed model of a handheld gun or grenade needs no export.

`assets/flansmod/muzzle-measurements.json`, one per module, holds what measuring
the models of its packs produced, with the inputs those measurements stay valid
for: the measuring code, the options that decide what a measurement returns, the
pack's definitions with their categories and aliases, the vehicle seats with
resolved gun bindings, and a digest of the model sources the pack ships. Older
entries use the definitions of the packs that supply those guns. Startup checks
the local cache first and reads a module's shipped index only on a local miss.
In development, verification reuses the model inventory and checksums from the
local cache scan. Startup logs time shipped index reads and verification separately.

Classes that only read or hold definitions (`GunType`, `DriveableType` and the like) do not count as measuring code:
released files still name their digests, which are ignored. What measuring reads from a type counts by value instead
(`type values`: model name, scales, barrel count, shoot points and seat guns), so a change of anything else in a
definition, a category or those classes invalidates nothing. Files and confirmations from before that input still
depend on whole definitions until the next export confirms them. When measuring starts to read another value of a
type, add it to `MuzzleMeasurementCache.typeValues`.

The measuring code counts by what it does (`measuring code`, one input per class), not by its class files. Formatting,
line numbers, annotations, the order of members and code that only draws (methods taking a pose stack or vertex
consumer and private helpers, unless a method that counts calls them) invalidate nothing. Mark any other helper that
only drawing code calls with `@DrawingOnly`, or its changes make every pack outdated. `ModelMuzzleMeasurement` holds
the measuring itself; which models are measured is decided in `MuzzleMeasurementRun`, which does not count. Files and confirmations from before that input
still depend on whole class files until the next export confirms them.

Measuring needs the loaded content, so unlike the texture index this file is
produced by a run and committed:

```
gradlew :forge-1.20.1:exportMuzzleMeasurements :neoforge-1.21.1:exportMuzzleMeasurements
```

Each starts a dedicated server in `muzzle-export` below the version's game directory, measures the types that are new or
changed since the last export and compares the results with the files the modules ship. It keeps the shipped
measurements of every other type. `versions/<version>/muzzle-measured-models.json` records what each type was measured
with: the values read from its definition, its model class with all model classes that one extends or uses, without
their drawing code, and the meshes of the pack. The export rewrites this file, which ships with nothing. The log names
what was measured and why nothing could be kept. A change of the measuring code itself measures all models once more;
to force that, delete the file. A module that measures
differently gets a new file for that version, in `versions/<version>/resources/assets/flansmod`
of the module's folder (`src/<module>`, or `src/<repository>/<module>` for modules that share one repository). Run it
after changing the measuring code, the models of a bundled pack or a value that measuring reads from its types,
and before a main mod release that contains such a change. A module without models ships no file.

`-PexportPack=<module>`, such as `-PexportPack=wolffstarwarspack`, stores the results of that module only; separate
several with commas. It names the module folder, as all packs of a module share one file. The other modules keep their
files and confirmations. The run still loads every pack, because models may come from another one. It stops without
storing anything when a module needs a confirmation but the measuring code or options changed since the others were
confirmed: export all packs then, as before a main mod release.

Results are the same when every value is within a thousandth of a model pixel of the shipped one, so rounding does not
count. A module whose results are the same keeps its file untouched, so a change of the
main mod alone never changes, or releases, a content pack. The main mod confirms
the old file for the new inputs instead, in
`versions/<version>/src/main/resources/assets/flansmodultimate/muzzle-confirmations.json`. Each
confirmation names one exact shipped entry by digest, so it also covers jars that
are already published. The export rewrites this file; never edit it by hand. Its
digests belong to one Minecraft version, so always export both.

Run it only in a checkout that holds every pack repository below `src/`: packs that are missing lose their
confirmations. After a run through `scripts/run-on.ps1`, fetch `versions/<version>/build/generated/muzzleMeasurements`,
one version at a time because the file names are equal, and put `muzzle-measured-models.json` back into the version
folder along with the others. The next job resets the tracked copies in the slot.

Digests always describe the compiled classes, not the ones in a finished jar, which may be remapped. The mod jar
therefore carries the digests of its measuring code (`generateMuzzleMeasuringCode` writes them at build time), and a
pack jar whose model classes were remapped lists the sizes and checksums they were compiled with
(`assets/flansmod/remapped-models.json`).

`checkMuzzleMeasurements`, which every content-pack jar depends on, fails
the build when a stored file was measured by other code and is not confirmed for
the current one, and names the classes that moved on; a module that ships no measurements yet passes.

A pack that measures a model another pack ships is bundled as well. Its entry
names every such class, and a launch resolves each of those names again, which
costs a lookup rather than loading and measuring the model: the entry holds while
each name resolves to the same class in the same pack and that pack's model
sources are unchanged, so installing or editing any other pack leaves it alone.

The same holds for models a module compiles from its Java sources, as the Manus, official and Wolff packs do. The model
digest of a pack covers only its `models` folder of legacy class files; the game loads the compiled ones from the class
path, so the entry names the size and checksum of each class itself. Files and confirmations from before that input do
not notice a change of such a class until the next export confirms them.

One case is deliberately never bundled, because no stored entry can promise it:
an installation whose game folder holds loose `.obj` or `.mtl` files, which any
model may read instead of its own.

The log says what a launch reused: `N of the reused pack(s) were read from the
measurements their own module ships`, next to the line counting what it measured.
