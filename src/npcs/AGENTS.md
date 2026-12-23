# NPC Vehicles & Soldiers module

- Separate mod `wolffsmodnpcs` ("Flan's Ultimate 2: NPC Vehicles & Soldiers"), built by
  `npcsJar`. Flan's Mod Ultimate and Custom NPCs are both mandatory dependencies.
- Custom NPCs classes may only be referenced from this module. The main mod treats Custom NPCs
  as optional and must not depend on it.
- Keep NPC behaviour server-authoritative, and keep client-only code out of common entrypoints.
- Mixins into Custom NPCs classes use `remap = false`. On 1.20.1, Custom NPCs is SRG-named in production
  and Mojang-named in the development dependency, so a vanilla method it overrides is targeted by both
  names, for example `method = {"tick", "m_8119_"}`. On 1.21.1 both are Mojang-named, so use only the
  Mojang name, for example `method = "tick"`.
- All Custom NPCs entity hooks belong in `EntityNPCInterfaceMixin` and all fallback ranged-AI hooks
  in `EntityAIRangedAttackMixin`, following the shared one-mixin-per-target rule in
  `src/main/java/com/flansmodultimate/mixin/AGENTS.md`.

## CNPCPlus-Fix

CNPCPlus-Fix (mod id `cnpcplus`) is an optional addon that patches the same Custom NPCs classes. Every feature and fix of
this module works without it, and the module works with it installed.

- Before hooking a Custom NPCs method, check whether CNPCPlus-Fix hooks it too, and state in the Javadoc which of the two
  decides. Prefer a hook that gives the same result with or without it; use `NpcPlatform.hasCnpcPlus()` only where the two
  would otherwise conflict.
- It often answers a method early with a cancelled `HEAD` injection, which skips every injection at `RETURN` or `TAIL`. A
  result this module has to adjust in every case needs MixinExtras' `@WrapMethod`, and a call `@WrapOperation` rather than
  `@Redirect`.

## Older Custom NPCs build on 1.21.1

The NeoForge 1.21.1 Custom NPCs build is older than the Forge 1.20.1 one and lacks some of its
features, methods and overloads; master code is written against the newer build.

- When merging master into 1.21.1, check every Custom NPCs class, member, overload, GUI widget and
  behaviour a change relies on against that branch's Custom NPCs jar in `libs/` (`javap` or the
  bytecode tests), not only against compile errors: mixin targets are strings, so a missing one fails
  only in game. There, `NpcMixinTargetsTest` checks every mixin's targets, injection points and
  handler signatures.
- An API difference with an equivalent in the installed build goes through `CustomNpcsPlatform`
  (or `client.NpcClientPlatform` for client-only calls), so the shared callers stay identical.
- A feature the installed build lacks is reimplemented in this module, with additional mixins into
  the Custom NPCs classes where needed, as a temporary solution until a newer build provides it, as
  was done for the tactical variants (`tactics.CustomNpcTactics`, `GuiNpcAIMixin`, `INPCAiMixin`).
  Keep the stored data and script-facing names of the upstream feature, and record the gap in
  `docs/minecraft-version-code-differences.md`.

## Flan's Mod Ultimate API

This module is the first consumer of the public API in `com.flansmodultimate.api`, and is used
to grow that API into something other mods can rely on. Follow the API rules in
`src/main/java/com/flansmodultimate/api/AGENTS.md`.

- For every new feature, and whenever this module needs anything from the main mod, assess
  whether it belongs in the API: behaviour or data another mod could plausibly reuse, and that
  can be abstracted without much effort. When it does, add or extend the API in the same change
  and have this module call the API rather than the internals.
- Import nothing from the main mod but `com.flansmodultimate.api`, so the module depends only on
  the MIT-licensed API and survives internal refactoring. A need the API does not cover is met by
  extending the API, or, when it is specific to this module, by the module's own code.
- Loader and Minecraft version differences go through the module's own `platform` package
  (`NpcPlatform`, `CustomNpcsPlatform`, `client.NpcClientPlatform`, `network.NpcNetworkPlatform`,
  `network.NpcPacketIO`, `world.NpcSavedData`), never the main mod's `com.flansmodultimate.platform`
  classes. Each maintained branch keeps its own versions of these files.
- Report the assessment in the change summary: what was added to the API, and what the module
  implements itself and why.
