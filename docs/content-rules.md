# Rules for pack content

For models, textures, icons, sounds, weapons and vehicles of the content packs. The Star Wars pack adds its own rules in
`src/wolffstarwarspack/AGENTS.md`, the Germany pack in `src/wolffgermanypack/AGENTS.md`.

- **Relatives look alike.** Keep affiliated models (same faction, series or manufacturer) consistent in style and level of
  detail: similar box count for their size, round shapes built the same way, similar texture density, shading, wear and line
  strength. Before making or refining one, compare it side by side with its finished relatives. Take proportions and colours from
  the original, but simplify its details to the level of the relatives.
- **Real size.** Handheld weapons and vehicles have about their real size next to the player (1 block = 1 m), and firearms stay
  visible in third person instead of sinking into the arm. The Germany pack's `AGENTS.md` has the formula and limits for its weapons.
- **Vehicles, ships, towed guns and planes** of Wolff's packs: read `docs/vehicle-norms.md` first (scale, box count, texture
  fineness, track links and mounted weapons).
- **Item icons** of Wolff's packs: read `docs/icon-norms.md` first (size, outline, view and position by item type).
- **Every weapon has its category** in the category system (`src/main/resources/config/*_categories.json`), including its
  ammunition. If none fits a new weapon, create the category with researched values in the same change.
- **Check facts.** Historical facts taken from games are checked against sources online before building on them.
- **Artifacts.** Run `packsManagerJar` or `officialPacksJar` when their inputs or packaging change.
