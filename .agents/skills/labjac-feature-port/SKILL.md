---
name: labjac-feature-port
description: Find and port Labjac fork features that the Tyrants and Plebeians (TaP) packs use or that the fork hard-codes, batch by batch; not branch ports or analysis-only audits.
---

# Labjac Feature Port

Port gameplay features of the Labjac Flan's Mod fork into this mod, prioritised by
what the Tyrants and Plebeians (TaP) content packs actually author, plus behaviour the
fork hard-codes without a key. Work in batches the user picks, one batch per request.

For Labjac features the fork itself is the authority on semantics. For original Flan's
behaviour underneath it, `flans-version-porting/references/legacy-to-modern.md` still
applies (1.7.10 first). Read that reference only when a batch touches pre-Labjac
mechanics.

## Inputs

- Reference: `../Flan's Mod Sources/Mr-Monorisu-Brazila-master/src/main/java/com/flansmod/` (1.7.10 Java).
  The large files (`EntityDriveable`, `EntityVehicle`, `EntityPlane`, `EntitySeat`,
  `FlightController`, `TickHandlerClient`, `DriveableType`) are read by `rg -n` and range only.
- Pack corpus: the TaP zips. They move between folders under `run/` (`flan`, `flan2`,
  `flanTEMP`, backups), so locate them with `find run -maxdepth 3 -iname '*Tyrants*'` first. Read
  them in place with `python3 -I` and `zipfile`; never unpack them into tracked paths.
- Ledger: `reports/feature-gap-analysis-mr-monorisu-brazila.md`. Its "Pack-driven ports"
  batch list and the per-feature "Present / Missing / Checked" lines record what is
  already ported, classified as dormant, or deliberately left out. Read the relevant
  sections before proposing anything, so nothing is ported or rejected twice.

## Find candidates

1. **Key inventory.** Run `scripts/tap_key_inventory.py <pack zip> <output.tsv>` from
   this skill directory. It lists every `(type folder, key)` pair TaP authors that has no
   string literal in our sources, with file and occurrence counts and whether the fork
   has the literal. Sort by file count.
2. **Rule out false gaps** before calling a key unported:
   - Parsing is case-insensitive; aliases and `Real*` prefixes are stripped by readers.
   - Several readers build key names at run time, so a missing literal proves nothing:
     `VehicleOpticsReader` (`SeatOptics*`, `PilotOptics*`), directional melee
     (`Melee<Dir>*`, `Add<Dir>Node`), `TracerBeam.read` (`TracerBeam*`,
     `AlternateTracerBeam*`), category-injected values. Grep the reader for the prefix.
   - Built-in categories (`src/main/resources/config/*_categories.json`) may already
     supply the value under its real-world key (wing area, climb rate, top speed).
3. **Check what the fork really does with each key.** Trace the field to its readers.
   Classify it as one of:
   - dormant: parsed and never read, or only in commented-out code;
   - needs nothing: we already behave that way;
   - conflicting: its units or model clash with ours, such as unitless armour against
     millimetre armour;
   - portable.
4. **Hard-coded sweep.** Key comparison misses behaviour with no key or with a default
   that applies to every vehicle: sonic booms, the G-meter, ramming, seat punch-out,
   in-flight rearming. When the key list runs dry, survey the fork's entity and client
   classes for such mechanics. A focused read-only subagent works well, given the list
   of what is already ported so it does not report it again.
5. **Rank and propose.** Group portable items into coherent batches, such as aircraft
   feel or collisions and crew. Rank them by TaP file count and gameplay weight, and let
   the user choose. Say which items need nothing and why.

## Port a batch

- Map the fork's behaviour onto existing systems first; check that nothing equivalent is
  ported under another name. Port semantics, not the fork's code.
- **Defaults:** the fork often turns features on for every vehicle, such as
  `primaryScreenShake 5`, `terrainPenalty 0.5`, `maxG 6` and run-over damage. Make a
  feature opt-in unless its default is clearly safe for every pack, and record the
  choice in the ledger. Leave global behaviour changes to the user.
- **Units:** fork speeds are mph and its `MaximumSpeed` collides with our legacy speed
  cap; health values are pack units; several gameplay figures are the fork's own formulas
  rather than physics, the G-meter among them. Prefer the resolved real-world profile
  (`getResolvedPhysics()`) for real values, and replicate a gameplay formula as-is
  rather than inventing a physical one that behaves differently.
- **Server authority:** keep state on the server; sync what clients draw through entity
  data or a packet. Bump `PROTOCOL` in `platform/network/NetworkPlatform.java` when a
  packet is added or changed. Client-only effects go through `hooks/IClientRenderHooks`
  with both `ClientRenderHooksImpl` and `ClientRenderHooksNoop`.
- **Prediction:** a piloted aircraft is also simulated on its pilot's client. Any random
  jitter in physics must use a seed both sides share, such as entity id and `tickCount`.
- **Players' controls:** never override a player's aim or input from the server. Seat
  automation exists for non-player occupants only.
- **Sounds:** this mod ships no sound assets, and registered sound names are lower case.
  Use the pack's sound when it is registered; otherwise fall back to a vanilla event by
  its `minecraft:` id. Never look up a mixed-case name.
- **Kills:** credit damage that a player causes indirectly, such as rams, crew deaths
  and remote weapons, to that player, with a generic fallback where the game refuses
  the hit.
- **NPC module:** if the feature matters to NPC crews or vehicles, expose it through
  `com.flansmodultimate.api`. The NPC module may import nothing else.

## Finish a batch

- Tests: parsing tests that call a type's protected `read` live in the
  `com.flansmodultimate.common.types` test package. Pure formulas go in small helper
  classes with their own tests.
- New text goes into all 11 locales (`src/main/resources/assets/AGENTS.md`).
- Docs, each in the same batch:
  - wiki rows in `../Flans-Mod-Ultimate-2.0.wiki/ConfigReference.md`;
  - a changelog line (read `docs/changelogs.md`);
  - in the ledger, a numbered batch entry under "Pack-driven ports" and the feature
    section's Present/Missing lines updated, with deliberate omissions and their
    reasons stated.
- Validation: Focused for parser-only keys, Analysis for runtime behaviour, through
  `scripts/validate.ps1` from the repository root. Do not raise the complexity of a
  method already over SonarLint's limit; extract a helper instead. Suppress required
  NaN-guard comparisons (`java:S1940`) with a reason.
- Report: what was ported, what needs nothing and why, what was left out and why, and
  what most needs checking in game. Do not run the game unless asked.
- Commit only on request. The worktree is shared, so classify every hunk of a shared
  file before staging, and commit someone else's lines in a shared file only through a
  temporary index or patch. No AI attribution.

## Research subagents

Weapon-adjacent features, such as drones, munitions and warheads, can trip automated
safety checks in research subagents. Phrase their briefs as the game mechanic to
reimplement. If one is stopped anyway, tell the user and offer a new session instead
of redoing its work in the same conversation.
