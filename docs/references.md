# Reference sources outside the repository

Read them directly when behaviour, formats or earlier implementations need checking. They are read-only: never edit them
unless asked. The legacy and fork sources sit together in `../Flan's Mod Sources/`, whose name contains a space and an
apostrophe, so quote it in shell commands.

| Path | What | Rank |
| --- | --- | --- |
| `../Flan's Mod Sources/FlansMod-1.7.10` | The original 1.7.10 project | **Primary** for legacy behaviour, content-pack formats and gameplay semantics |
| `../Flan's Mod Sources/FlansMod` | The original 1.12.2 project | Secondary: when 1.7.10 is ambiguous or the question concerns newer loaders. If they disagree, 1.7.10 wins unless the user says otherwise |
| `../Flan's Mod Sources/FlansMod-1.8` | Flan's Mod 5.3.1 for Minecraft 1.8, with the original Apocalypse module; its packs are in `run/Flan/` | Tertiary: behaviour of that release, or dating a change between 1.7.10 and 1.12.2. Never outranks 1.7.10 |
| `../Flan's Mod Sources/Mr-Monorisu-Brazila-master` | The newest source of the Labjac fork | Inspiration for other implementations, not authority |
| `../Flans-Mod-Ultimate-2.0.wiki` | This project's wiki repository | Documented behaviour; update it when a new mechanic or fundamental change needs explaining |
