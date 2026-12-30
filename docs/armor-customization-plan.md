# Armour paintjobs and armour attachments: design

Written on 2026-12-27. **Status on 2026-12-29: all steps are built, Part A (armour paintjobs) and Part B (armour attachments) with
phase 6. The Germany pack is converted, and the looks, the clicks and the old items are checked in the game.** What is left is
optional and listed at the end.

It covers two features that build on each other:

- **Armour paintjobs** change the look of a whole piece. Feldgrau and steingrau become one tunic with two paintjobs.
- **Armour attachments** are items worn on a piece: Waffenfarbe, division tabs, medals, decals and emblems.

The points that needed a decision are collected in [Decisions](#decisions). Names of new definition keys are proposals.

## Goals

- Many looks from few items, without one item per combination.
- Creative tabs still show complete uniforms. Players who ignore the new features notice no difference.
- Classes, teams and bots can name paintjobs and attachments, and can restrict what bots combine.
- Old worlds, saved loadouts and content packs keep working. Packs that use none of the new keys load as before.
- Both Minecraft versions behave the same.
- The normal textures never contain a sensitive symbol. The encrypted versions are chosen as they are today.

Attachments change only the look at first. Protection, weight and effects stay with the armour piece. The jetpack is the one
exception, because it already exists.

## What exists today

| Part | State | Consequence |
| --- | --- | --- |
| Paintjobs | `PaintableType` serves guns, gun attachments and vehicles, with dyes, icons and the paintjob table | Armour can use the same base |
| Jetpack | `JetpackAttachment` stores the whole jetpack item in the chestplate's data. A click attaches it, a right click removes it | Works as a model for all attachments |
| Class syntax | `chestplate+jetpack` for armour, `Paintjob=<number>` for starting items | Can be extended |
| Single pieces | `ArmourOption` lets players choose hat, tunic, trousers and boots | Stays, and can name paintjobs and attachments |
| Old names | `Replaces <old name> [<uniform>]` exists for classes and teams, not for items | Needs a counterpart for armour |

Figures from the Germany pack:

- It has 410 armour pieces. **82 are steingrau pieces with a feldgrau twin**, and all 82 twins have the same model and stats.
- A further 66 pieces (32 black, 16 desert, 12 forest, 6 winter) match their base piece in model and stats. They are
  candidates for paintjobs, but some may have other insignia, so each needs a look.
- The armour uses 373 images. **196 of them are 4096×2048 pixels, which is about 32 MB each in graphics memory.**

## Part A: armour paintjobs

### Definition

`ArmorType` becomes a `PaintableType`, so the existing keys work unchanged:

```
Name Wehrmacht Feldwebel Field Tunic
ShortName GermanCoatFeldwebelFeldgrau
ArmourTexture wolffgermany_wehrmachtfeldwebelfeldgrau
PaintjobName Feldgrau
AdvPaintJob Steingrau wolffgermany_germancoat wolffgermany_wehrmachtfeldwebel gray 1
Replaces GermanCoatFeldwebel Steingrau
```

- The piece itself is the default paintjob. `PaintjobName` is new and gives it a name to show.
- Paintjobs are numbered by their order in the file, and items store the number. New paintjobs must be added at the end. A
  test for the bundled packs should enforce this.
- A paintjob carries its own full image, so small differences in insignia between two colours are kept.

### In the game

- The paintjob table accepts armour. The dyes come from the definition.
- The tooltip names the paintjob, and the inventory icon can follow it, as with guns.
- The armour tab shows only the default paintjob. Showing every paintjob would bring back the long lists.
- Stats, enchantments and wear do not change when a piece is painted.

### Classes, teams and bots

A piece is written as `piece@paintjob`:

```
Chest GermanCoatFeldwebelFeldgrau@Steingrau
ArmourOption Chest=GermanCoatSchuetzeFeldgrau@Steingrau For=steingrau Bots=false
```

`@` is free. `:` is used in item names, `+` for attached parts, and `;` and `=` in uniform choices. Colours are matched
through the uniform, so a bot gets a steingrau tunic only with a uniform that names one.

### Old items and names

**The trap:** today the plain name, such as `GermanCoatFeldwebel`, means *steingrau*, and feldgrau has the suffix. If the plain
name became the merged piece with feldgrau as default, every steingrau tunic in existing worlds would turn feldgrau.

**Proposal:** the feldgrau item survives, and the plain name becomes an old name for it in steingrau.

1. `Replaces GermanCoatFeldwebel Steingrau` makes every lookup of the old name return the new piece in steingrau. Classes,
   teams, loadouts, armour boxes and categories keep working without being edited.
2. The old item stays registered but hidden. It has no definition of its own: it uses the new piece with a fixed paintjob, so it
   looks and protects as before, also in a chest.
3. When it is in a player's inventory or worn, it turns into the new item. Wear, enchantments, name and jetpack are kept.
4. `/give` and recipes that use the old name still work and give the new item.

The loaders can also redirect a missing item to another one, but only the name. The colour would be lost, so this is not
enough by itself.

The surviving short name keeps its `Feldgrau` ending. Players only see the display name, which loses it.

## Part B: armour attachments

### The item

A new definition folder `armorAttachments` with its own item type and its own creative tab, "Armour Attachments". The code
name is `ArmorAttachmentType`, because `AttachmentType` belongs to guns.

### Attachment points

Each armour piece lists the points it offers. A point holds one attachment unless the piece allows more.

| Piece | Points |
| --- | --- |
| Helmet, cap | `front`, `face`, `left`, `right`, `cover` |
| Tunic | `piping`, `collar`, `shoulders`, `breast_left`, `breast_right`, `neck`, `sleeve_left`, `sleeve_right`, `back` |
| Trousers | `piping`, `belt` |

The list is open: a pack may use other names, and a point only needs the same name on both sides.

### Three kinds of attachment

**1. Colour.** The garment has a small grey mask for the area, and the attachment brings only a colour. One Waffenfarbe item
then works on every tunic with a mask.

```
# on the tunic
AttachmentPoint piping
TintMask piping wolffgermany_piping_m36 1024 256 512 256

# on the attachment
Name Waffenfarbe Artillery
ShortName WaffenfarbeArtillery
Point piping
Tint 200 30 40
```

**2. Image.** Division tabs, decals and emblems bring a small picture. It must fit the cut of the garment, so both name a
**layout**. An attachment fits every piece whose layout it has a picture for, and no list of single tunics is needed.

```
# on the tunic
AttachmentLayout m36

# on the attachment
Point collar
Patch m36 wolffgermany_collar_example 1200 300 128 64
Patch m43 wolffgermany_collar_example 1180 310 128 64
```

The four numbers are the position and size of the patch on the garment's texture sheet.

**3. Model.** Medals, goggles or a pouch bring a 3D model with its own texture, drawn on top like the jetpack. `ModelOffset <layout>
<x> <y> <z>` moves it into place on a layout. An attachment without such lines fits every piece that has the point.

One attachment may combine all three.

### Included attachments

`DefaultAttachment <short name>` lists what a piece comes with. The rule on the item:

- **No attachment data:** the piece has its default attachments.
- **Attachment data, even an empty list:** exactly what the data says.

So items from the creative tab, crafting, classes and old worlds all look complete without changing their data. Taking the
first attachment off writes the list. An old tunic also keeps its insignia when they move from its image to an attachment.

### Putting on and taking off

- In the inventory, a click with an attachment puts it on the first free point that fits. A right click with an empty hand takes the last
  one off. This is how the jetpack works now.
- The paintjob table has a second page for armour. It shows what the piece wears, its free points and the fitting items the
  player carries, with the piece on an armour stand. At a full point, a new attachment replaces the last one.
- The server checks every change. Era restrictions remove a blocked attachment and give it back, as with jetpacks.
- The tooltip lists the attachments.

Attachments are stored as whole items in the data of the piece. The jetpack is in the same storage, at the point
`back`, and a piece without that point still takes one. The old entry `FlansJetpack` is still read, and moves over at the next
change.

### Classes, teams and bots

```
Chest GermanCoatFeldwebelFeldgrau@Steingrau+WaffenfarbeArtillery
ArmourAttachment WaffenfarbeArtillery
ArmourAttachment DivisionTabExample For=ss_field
```

- `+` adds attachments to one piece, as it does for jetpacks.
- `ArmourAttachment` applies to the whole class and goes on every worn piece it fits. A crew class needs one line, and no uniform
  has to be repeated.
- `For` has the same meaning as in `ArmourOption`. There is no `Bots`: a class attachment is no choice, so everyone in the class wears it.
- A named attachment replaces a default one at the same point.
- Every other default stays: a class wears its pieces as the creative tab shows them.

Players change the attachments of each point in the class menu. Default, nothing and every attachment that fits are offered:

- A class offers the attachments of its own pack and of the pack of the piece. `AttachmentChoice` limits this to the attachments
  and points it lists, or to `none`. The jetpack is never offered.
- The choice travels and is saved with the uniform: `heer_rifleman#forest;chest.collar=signals;chest.breast=none`.
- The server remembers it for every class. Another class or team, a death and a new round keep it, and the menu need not be
  confirmed by clicking the class.
- The server ignores what the class does not offer or the piece does not take, so an old choice cannot break anything.
- The server option `classAttachmentChoice` switches the choice off. Bots always wear the defaults.

## Drawing and performance

**Correction to my first idea.** I had suggested combining everything into one stored image per outfit. With images of 32 MB each,
a few dozen different soldiers would fill the graphics memory. This design uses patches instead:

- A patch draws only those faces of the garment that lie in its rectangle again, with the small image on top. Minecraft draws
  armour trims in a similar way.
- The faces are found once per model and patch and then kept.
- A Waffenfarbe mask is one small image, used in every colour.
- Beyond a set distance, patches and small models are not drawn. The existing level of detail for armour sets that distance.
- Each attachment adds draw calls. Measured on 2026-12-28 on 1.20.1 without shaders, with one Waffenfarbe per wearer:
  400 wearers within 18 blocks took 13.3 ms per frame with and 12.4 ms without attachments, so about 0.25 ms per
  100 close wearers. 100 wearers stayed at the 120 fps limit either way. With shaders it is not measured yet.
- In a profile `renderAttachments` looks several times more expensive than that, because it also closes the batch of the
  tunic itself. Compare the whole `CustomArmorLayer.render` with and without attachments instead.

Paintjobs cost nothing extra: a painted piece uses one image, as today.

**Possible later gain:** many tunics differ only in rank insignia. If ranks became patches too, much of the 32 MB images would no
longer be needed. The enlisted and NCO tunics now work this way, see [Rank insignia](#rank-insignia).

## Textures

- A garment whose insignia become removable needs a clean image without them. This is the largest part of the work, and it has to be
  done by script and checked by eye for each cut.
- Every sensitive patch exists twice: a neutral one in the normal files and the historical one in the encrypted files. The same holds
  for names. The normal version of a sensitive tab is a plain tab without a symbol.
- Clean images must not reveal a symbol that the normal version hides. That includes the colours under fully transparent pixels.
- Position differences between cuts are handled by the layouts.

## Rank insignia

The enlisted and NCO tunics have a `rank` point: 61 tunics became 9, with 42 rank attachments. It began as a trial with the army field
tunic. The officers and generals of all branches followed, see [Officer ranks](#officer-ranks).
Tunics of named people and pieces with a cut of their own, such as the Reichsmarschall's, keep their rank.

Camouflage and paratrooper garments have no straps and show the rank as a badge on the sleeve: green bars and leaves for the army and
the Waffen-SS (introduced in August 1942) on the left upper arm, wings on both arms for the Luftwaffe. The badge is a small model of the
same rank attachment, which only appears on the layouts `camouflage_army`, `camouflage_special_corps` and `paratrooper_smock`. The classes
that wear camouflage name their rank.

A uniform that fits every rank has one base, that of a private. Its layout `corps_all_ranks` takes images of the officer and general ranks
that bring their own straps. The ceremonial tunic and the uniforms of the American General Corps use it.

The American General Corps has three uniforms on one bare tunic: for enlisted men and NCOs, for officers and for generals. They differ only in
their default attachments, after *The Man in the High Castle*: a black roll-neck and Y-straps for the men, a white shirt and tie, the cross
strap and the America Shield for officers, and a gold sleeve eagle for generals.

The shirt has a point of its own, `shirt`. The tunic marks the front of the shirt with a `TintMask`, and the attachment brings the colour as
`Tint` and the collar with the tie as a model. A white front drawn as a `Patch` would vanish at about 20 blocks, a `Tint` stays visible for longer.

Every uniform with an open collar has this point: the uniforms of the General Corps, the Security Corps and the American General Corps, the
Supreme Commander, the ceremonial tunic, both Leader uniforms, Rommel, the Luftwaffe officers and generals, the navy jackets and the tank jackets.
All shirts fit all of them. `ModelOnLayout` gives the Luftwaffe its woven tie and the navy jacket its painted front. Where the texture still
shows the default shirt, `PaintedAttachment` names it, so it costs no extra drawing, and `BareTint` covers it once it is taken off.

| Tunics | Attachments | Bare tunic |
| --- | --- | --- |
| Army field tunic | 12 `RankArmy…` | Schütze |
| Special Corps field tunic, General Corps and Security Corps uniforms | 8 `RankSpecialCorps…`, shared by all three | Schütze or Mann |
| Luftwaffe field tunic | 10 `RankLuftwaffe…` | None: the gull of the Flieger is his default attachment |
| Pea jacket, shirt, senior NCO tunic and naval artillery of the navy | 12 `RankNavy…` | Naval artillery only. The star of the Matrose and the straps of the Bootsmann are default attachments |

- One attachment per rank brings all of its insignia: the sleeve badge of the enlisted ranks, or the lace and pips of both shoulder
  straps and the lace of both collar halves of the NCOs. A rank fits several tunics through a patch per layout.
- The tunic lists `rank` before `piping`, because attachments are drawn in the order of the points. The branch colour then lies over
  the lace. On the Luftwaffe tunic `rank` comes after `piping`, because the gulls lie on the coloured collar tab.
- The images hold only what the rank adds, partly transparent at the edges, so one image fits every cloth colour. Two NCO ranks have
  a tropical version with copper-brown lace.
- Each former tunic has a `Replaces` line with its paintjob and rank. It stays a ready-made item in the creative tab, and classes and
  worlds that name it need no change.

Result of the army field tunic, compared in game with the former tunics:

- Looks: at most 0.2 % of the pixels of a close-up change. The collar lace of the NCOs is about one pixel wider.
- Drawing time: about 0.1 ms per 100 soldiers of mixed ranks, and 0.2 to 0.3 ms per 100 soldiers of the same rank.
- Graphics memory, calculated: the 11 ranks in one colour need about 350 MB as tunics of their own. One tunic with ranks needs 32 MB and up
  to 2 MB per rank.
- The lace at the back of the collar is on another part of the sheet and needs a small image of its own (`..._nco_collar_edge`).

The other branches measured the same: at most 0.25 % of the pixels of a close-up change, and a mixed crowd takes about 0.1 ms longer per 100
soldiers. Two changes are intended: the collar tabs of the Luftwaffe's enlisted ranks sit where those of the NCOs do, and the
Matrosenoberstabsgefreiter has two braided chevrons.

### Officer ranks

The seven field tunics of the army officers, Leutnant to Oberst and the tropical one, are one tunic with 5 `RankArmy…` attachments. A
bare tunic is that of a Leutnant.

- The company and staff cuts differed only in the shoulder cords and one collar button, so they became one item.
- The staff officers' cords have another outline than those of the company officers. Their attachments bring a `TintMask` of their
  own, which takes the place of the tunic's mask on the same area and covers its piping. Without a branch colour, `BareTint` hides the
  tunic's piping as usual.
- Every mask is a draw of its own for each soldier. So one image now holds the piping of both shoulder straps, on all tunics.
- The layout `officer_straps` stands for the usual shoulder straps, so the ranks also fit the great coat.
- Staff officers wear no holster. Their `Replaces` lines take the default one off with `-GermanBrownPistolHolster`.
- Compared in game with the former tunics: under 0.6 % of the pixels change from the front and under 4 % on the finely braided straps,
  which cannot be seen by eye. 400 soldiers take the same time to draw, 11.9 to 12.7 ms per frame before and 12.2 to 12.3 ms now.

The six field tunics of the Luftwaffe officers became one tunic with 6 `RankLuftwaffe…` attachments:

- Their collar tabs show the rank as well. The texture has plain yellow tabs, and one mask colours both. The gulls and the wreath are
  part of the rank and lie on the tab with soft edges, in every branch colour. So Leutnant is a default attachment too, and
  `rank` comes after `piping`.
- The mask of the staff officers fills the whole strap, because their cords are drawn over it.
- Rank image and mask lie on each other, so both have the same rectangle, `87 400 593 749`, with the tabs and the straps. With different
  rectangles the model is cut differently, and parts of the wreath vanished on coloured tabs. One rectangle for both also saves draws.
  The tunic of the enlisted ranks does the same.
- The mask reaches three pixels over the white edge of the tabs. It floats just above the cloth, and a line of yellow showed beside it.
- The Luftwaffe version of the officers' great coat takes the same ranks. It is a paintjob, so `PaintjobLayout` gives it a layout of its own.
  The Luftwaffe ranks fit no other version of the coat, and the army ranks do not fit this one.
- Compared in game with the former tunics: they look alike in yellow, and in other branch colours the wings and wreaths are complete
  now. 400 soldiers of mixed ranks take 12.5 ms per frame instead of 12.2 ms, 400 staff officers 13.5 ms instead of 12.5 ms.

The other 55 tunics of officers and generals became 9, with 32 rank attachments:

| Tunics | Attachments | Bare tunic |
| --- | --- | --- |
| Navy officers and admirals | 12 `RankNavy…` | No sleeve rings |
| Special Corps field tunic, one for officers and one for generals | 11 `RankSpecialCorps…` | Plain tabs and straps |
| General Corps and Security Corps, each with one for officers and one for generals | The same 11 | Plain tabs and straps |
| Army generals | 4 `RankArmyGeneral…` | Generalmajor |
| Luftwaffe generals | 5 `RankLuftwaffeGeneral…` | Plain tabs |

- Officers and generals keep separate tunics, because the generals' sleeve eagle, buttons or collar differ. Layouts such as
  `special_corps_officer` and `special_corps_general` keep a rank from the wrong tunic.
- One attachment serves three corps. It brings a `Patch` for each layout, because cloth and shoulder straps differ.
- From StandartenCommander on, the rank fills both collar tabs and covers a division tab. The right tab is an image of its own with the
  rectangle of the division tabs, `127 616 392 200`. With another rectangle, the division tab showed through.
- Army and Luftwaffe generals take only the stars and batons from the image. The cords stay in the texture of the tunic.
- Compared in game with the former tunics: they look alike in every rank. 400 soldiers of mixed ranks take 13.1 ms per frame
  instead of 12.4 ms.

### Panzer, winter, summer and medic tunics

These tunics take the ranks of the field tunics. No rank needed an attachment of its own except `RankArmyLeutnant`.

- Summer, medic and winter tunics of the army and the winter tunic of the Special Corps use the images of the field tunic. The summer and medic
  models take the collar ends of the field tunic (`FieldTunicInsignia`). The sleeve badge of the medic sits below the red cross armband.
- The collar ends have layouts of their own, `feldbluse_collar` and `winter_collar`, because the winter tunics show them on another part of the sheet.
  The Special Corps has its own pair, `special_corps_feldbluse_collar` and `special_corps_winter_collar`. With shared names the ranks of one would fit
  the tunics of the other and show only their lace.
- The lieutenants of the army and the Special Corps fit the winter tunics too, with officers' cords, brighter collar bars and a silver cord round the tabs.
  The winter uniform of every NCO and officer class wears its rank through an `ArmourAttachment … For=Winter` line.
- The panzer tunics of the army, the Afrikakorps and the Special Corps were an enlisted and an officer tunic each and are one now. A bare tunic is
  that of a Schütze, so the company officers' images hold the cords as well. They serve all three tunics.
- NCOs have no collar lace on the panzer jackets. The tropical tunic has a collar of another height and copper-brown lace of its own.
- On the Special Corps tunic, officers have a silver collar edge instead of one in the branch colour. Their attachments bring an empty `TintMask` for
  that edge, so the colour of the tunic does not cover it.
- An overlay floats just above the cloth. Where a collar fold hides the edge below it, the image needs a gap or the colour of the cloth, or a dotted line shows.
- Compared in game with the former tunics: they look alike. 300 soldiers take the same time to draw, 27.0 to 27.8 ms per frame before and 27.0 to 28.6 ms now.

## Waffenfarbe and division tabs

- One item per branch, thirteen so far, shared by all tunics with a mask.
- It colours the shoulder strap piping, and the collar patches where the cut has them. Generals have their own insignia and no
  `piping` point.
- Also without the point: the General Corps, Security Corps and naval artillery uniforms, the ceremonial tunic and those of
  named people, which had no changing branch colour, and the camouflage and paratrooper garments, which have no straps.
- All cuts share one mask for the piping and one for the cloth between the braids of staff officers. Masks of
  collar tabs cover the whole tab where the rank is an attachment.
- Where the collar sits differently in the encrypted texture, a mask of the same name and size in `encrypted/` replaces it.
- Rank stays part of the tunic only for named people and pieces with a cut of their own. See [Rank insignia](#rank-insignia).
- Classes with a role of their own wear its colour: medics, pioneers, motorcycle riflemen and staff officers.
- Division tabs are 17 image attachments on `collar` with two layouts, `field_tunic` and `panzer_jacket`. They cover the right
  collar tab of the SS tunics. Thirteen follow the official plate in the SS soldiers' calendar of 1945; the skull, the Estonian,
  the penal brigade and the early Latvian tab are added.
- No `collar` point: generals, and garments without collar tabs. Ranks with oak leaves on both collars cover the division tab.
- The normal version shows sensitive tabs in plain black, with neutral names. The picture and the division name are in `encrypted/`.
- A default is what was mostly worn, not merely what was designed, and a tab without runes needs proof that it was worn in their
  place. Only the Estonian, Latvian and Ukrainian SS teams wear a tab by default. The Russian team has none that fits.

| Tab | Worn in place of the runes? | Use |
| --- | --- | --- |
| Estonian, arm with sword | Yes. It was unofficial at first and replaced the unpopular official one | Default |
| Galician, lion | Yes, from late 1943. Few of the later trident tabs were issued | Default |
| Latvian 1943, fire cross | Yes. Authorised in March 1943 and shown on a period photo. Some wore runes | Default. Its shape is a swastika, so it is sensitive |
| Latvian 1944, sun and stars | Only from late 1944 | Craftable |
| Guard Division, Mountain Volunteers, Dutch | Yes, as the normal tab | Craftable, no team |
| Croatian | Yes, from late 1943. Runes were not allowed, and photos show the tab | Craftable, no team |
| Italian, fasces | Yes, next to runes, at first on red | Craftable, no team |
| Flemish, Nordic | Partly. Runes were also common | Craftable. The Belgian and Danish teams wear runes |
| Walloon | Briefly, soon replaced by runes | Craftable. The Belgian team wears runes |
| Hungarian | By a few. Many wore blank tabs or runes | Craftable, no team |
| Penal Brigade | Authorised. Wear rests on a forum post only | Craftable, no team |
| Turkestan | No proof found | Craftable, no team |
| Albanian | Authorised, probably not worn | Craftable, no team |
| French, sword | Probably never produced for issue | Craftable. The French team wears runes |

- The uniforms you wanted left alone keep their insignia until you say otherwise.

## Order of work

Each phase can be used and released by itself. It ends with tests for both versions, the wiki and the changelog.

| Phase | Content | Finished when |
| --- | --- | --- |
| 1 | Paintjobs for armour, `@` syntax, `PaintjobName`, paintjob table | A test piece can be painted, and a class can name the colour |
| 2 | `Replaces` for armour with hidden old items. Merge the 82 pairs | An old world, a saved loadout and old class names give the right colours |
| 3 | Attachments with colours and images, storage, clicks, tooltip, tab, class syntax. **Trial:** one tunic with Waffenfarbe | You have seen the trial tunic and its speed is measured |
| 4 | Waffenfarbe for all suitable tunics, then division tabs | Every cut is checked in both texture versions |
| 5 | 3D attachments, page in the paintjob table, jetpack moved over | Old jetpack chestplates still work |
| 6 | Medals, helmet decals and arm shields as default attachments. Merge of 69 more colour variants. See [Phase 6](#phase-6-medals-decals-emblems-and-colour-variants) | Every rank, class and old item looks as before, apart from the changes listed there |

Phases 1 and 2 belong together in one release. Otherwise, players could collect items that are merged shortly afterwards.

## Phase 6: medals, decals, emblems and colour variants

Status: planned on 2026-12-28. Steps 6a to 6c are built, see [Steps](#steps).

### Two rules

1. **The progression stays.** The higher the rank, the more awards a tunic shows, exactly as today. The awards only move from
   the image into the default attachments of the piece.
2. **Classes look like the creative tab.** A class hands out every piece with its default attachments. A class names an attachment
   only where it differs, such as its Waffenfarbe or a national arm shield.

The second rule needs no new class syntax. A piece without attachment data already shows its defaults, and an `ArmourAttachment`
only replaces the default at its own point. 413 of the 501 classes name no attachment, so they follow automatically. The
officers' tunics are the first with `DefaultAttachment` lines. A test has to compare every class piece with the same piece from
the creative tab, and allow a difference only at points the class names.

Every tunic with a `piping` point comes with the usual Waffenfarbe as a default attachment:

| Tunics | Default |
| --- | --- |
| Heer and Waffen-SS tunics and coats | Infantry, white |
| Heer medic | Medical troops, cornflower blue |
| Panzer jackets and tropical panzer tunics | Panzer troops, pink |
| Luftwaffe | Flying troops and paratroopers, golden yellow. A new item, as its yellow is lighter than that of the cavalry |

- The images keep their painted colour. `PaintedAttachment` names it, and the game does not draw it a second time, so the defaults
  cost no drawing time. Without a Waffenfarbe, `BareTint` draws the colour of the cloth over it, one for each paintjob.
- The staff officers of the Heer and Waffen-SS and the medic show a colour in the creative tab that is not painted, so it is drawn.
- 19 classes no longer name the Waffenfarbe their tunic comes with. The panzer mechanics name pink for their winter tunic.
- `BundledArmorAttachmentsTest` finds class attachments that are missing, fit nothing, or repeat a default.

### Medals

Default attachments of all 69 officers' tunics, in one shared arrangement. Enlisted men and NCOs wear none, except for the
ribbons of the four Bootsmann ranks of the navy: long service, and the Eastern Medal for the two upper ones. The navy jackets have an arrangement of their own.

| Army rank (SS and Luftwaffe alike) | Ribbon bar | Buttonhole | Breast | Neck |
| --- | --- | --- | --- | --- |
| Private to Stabsfeldwebel | - | - | - | - |
| Leutnant | 1: Eastern Medal | - | - | - |
| Oberleutnant | 2: adds 4 years' service | Iron Cross 2nd class | - | - |
| Hauptmann | 3: adds a campaign medal | Iron Cross 2nd class | Iron Cross 1st class | - |
| Major | 4: adds the War Merit Cross | Iron Cross 2nd class | Iron Cross 1st class | - |
| Oberstleutnant | 5 | Iron Cross 2nd class | Iron Cross 1st class | - |
| Oberst (SS Oberführer) | 6 (7), with First World War awards | Clasp to the Iron Cross of 1914 | Iron Cross 1st class | Knight's Cross |
| Generals | 8 to 12 in two rows | Clasp to the Iron Cross of 1914 | Iron Cross 1st class | Knight's Cross |

The General Corps and the Security Corps have a similar row of their own, without the Eastern Medal. The navy officers have one as
well: they start with the Eastern Medal like the army and get the Iron Cross 1st Class as Kapitänleutnant. The Oberleutnant zur See
and the Kapitänleutnant wear the U-Boat War Badge.

- **New points:** `ribbon_bar`, `buttonhole`, `badge` and `wound_badge`, next to `breast_left` and `neck`. With one award per point,
  a named attachment always replaces the right one.
- **Ribbon bars:** one item per complete bar, 34 in all, named by the number of ribbons: 12 of the Wehrmacht and a single long service
  ribbon, 10 of the General Corps, 11 of the navy. Single ribbons that line up by themselves would mean up to 12 items on one tunic.
  All bars are put together from the same 15 ribbons on the medal texture (`ModelRibbonBar`).
- **Kinds:** the buttonhole ribbon is an image, because the field tunic of the men already has an empty face for it. The other awards
  are small 3D models, because that tunic uses the texture area of the officers' bar for cloth. This way every award also fits
  a private.
- **Layouts:** the awards sit at different heights on the field, officer, Luftwaffe and General Corps cuts, while the collar tabs share one
  layout. `AttachmentLayout` therefore accepts several names. The first one an attachment knows decides. The medals of the
  light and officer cut use the layout `feldbluse`, where both have the same places. The others are `luftwaffe`, `general_corps` and
  `navy`. The Knight's Cross hangs differently from the Luftwaffe collar and the navy shirt, so it brings models for them.
- **Combat badges:** 13 badges and the U-Boat War Badge, each a pierced 3D badge from the medal texture (`BreastBadgeModel`). War badges
  use the point `badge`, wound badges `wound_badge`, so a soldier can wear one of each on the left pocket. All tunics with a visible
  breast have both points; camouflage clothing, smocks and great coats have neither. Only the middle emblem differs between the two
  texture versions, so the medal texture has an encrypted counterpart.
- **Who wears badges by default:**

  | Wearer | Badge | Wound badge |
  | --- | --- | --- |
  | Feldwebel (SS Oberscharführer) | Infantry Assault Badge | - |
  | Oberfeldwebel, Stabsfeldwebel (SS Hauptscharführer, Sturmscharführer) | Infantry Assault Badge | black |
  | Oberleutnant | Infantry Assault Badge | - |
  | Hauptmann, Major | Infantry Assault Badge | black |
  | Oberstleutnant, Oberst (SS Oberführer) | Infantry Assault Badge | silver |
  | Generals and the Leader | - (Luftwaffe: Pilot Badge) | black |

  The Luftwaffe wears the Ground Assault Badge instead on the tunic of the men, and its officers the Pilot Badge. Panzer commanders and
  panzer Leutnants have the Tank Battle Badge, pioneer assault classes the General Assault Badge, and Grossdeutschland,
  Leibstandarte and Afrikakorps the infantry badge in bronze for motorized troops. In the navy, senior NCOs wear the Minesweeper War Badge,
  officers from Korvettenkapitän the High Seas Fleet Badge, and the naval artillery its own badge.
- **Navy clothing:** the pea jacket, the shirt and the U-boat leather jacket have the points for awards too. The pea jacket and the leather jacket also take a
  scarf, and all three the inflatable life jacket (`life_jacket`).
- The awards of named people can be taken off as well. The Leader, Rommel and the Reichsmarschall wear theirs as default attachments, each on a
  layout of its own. The Grand Cross and the Pour le Mérite (`neck_order`) only fit the Reichsmarschall, because he wore both at once.
- John Smith's uniform is a ready-made version of the "American General Corps General Uniform": rank, awards and the cuff title "New York" are
  attachments.
- The arrangement is sound: ribbon order and the buttonhole ribbon follow the period rules. The Knight's Cross for every
  Oberst and general is generous, as only about 7,300 were awarded. It stays, because it is part of the progression.
- The party badge of the General and Security Corps is an attachment at its own point `party_badge`, a default on their 39 tunics. The
  normal version shows it without the middle of the symbol. It also is one on the tunics of the Leader and the American General Corps.

### Helmet decals and arm shields

Two findings:

- **Arm shields belonged to the wrong piece.** On 12 foreign helmets and 5 foreign field caps the national shield on the sleeve was
  part of the headgear, and so was the cuff title of "Großdeutschland". Without it, the soldier lost his shield. They are attachments
  of the tunic now, see [Arm shields and cuff title](#arm-shields-and-cuff-title). The armbands of the General Corps and the
  sleeve diamond of the Security Corps were part of the peaked caps in the same way, and are attachments at `sleeve_left` now. The American
  corps wears the German tunics, so its classes name their own armband.
- **Some decals do not match what was mostly worn.**

| Decal | Finding | Result |
| --- | --- | --- |
| Army, Luftwaffe and navy eagle | Left off new helmets from the second half of 1943 | Default |
| Black, white and red shield | Ordered off on 21 March 1940, for the Luftwaffe on 12 June 1940 | Craftable, no default |
| SS runes | Worn on the right until late 1943 | Default. Hidden in the normal version |
| Party shield of the SS | Dropped in 1940 as well. Some soldiers kept it | Default only on the new early war helmet `GermanSpecialStahlhelmEarly`, together with the runes |
| Afrikakorps palm | Used on vehicles. Little or no evidence on helmets | Craftable. Default is the army eagle |
| National shields on foreign helmets | Arm shields are documented. No reliable proof found for helmet decals. One dealer says foreign SS volunteers had only runes from 1943 | Default, as decided: all 12 foreign helmets keep the look they had |

- Points: `left` and `right`, as images. All steel helmets share the layout `stahlhelm`, the foreign ones too. The helmets with gas mask and without insignia
  take decals as well, but come without.
- 19 decals are items. A point belongs to the item, so the French, Russian and Walloon shields exist for the left and the right side.
- The black uniform of the Leibstandarte comes with the early war helmet, the field-grey one with the runes only.
- The helmet without insignia stays an item of its own, because a class cannot take a default attachment away.
- The 12 foreign helmets and 5 foreign field caps are the same as the standard ones of army and SS, apart from their default decals, and were merged into them, together with the plain copy of the army helmet that
  the "Großdeutschland" classes wore. A `Replaces` line can name attachments after the paintjob, so an old foreign helmet keeps its national decal. Classes and teams name the standard
  helmet and the decal.
- The foreign helmets had service dates from 1941 on. The merged helmet has the dates of the standard one, and decals have none.
- `DustGoggles` at `front` and `GasMask30` at `face` have a 3D model. All steel helmets and the field caps M38 and M43 take them, and both can be worn together.
  The goggles need no `ModelOffset`, because their back and band reach inside the hat and so close the gap on the narrower caps.
  The steel helmets are wider, so the goggles have a second model for them, named by `ModelOnLayout stahlhelm`, and a third one for the flight helmet.
- `AntiGasGoggles` is the clear one-piece eye shield that Rommel wore on his cap. It shares the point `front` with the dust goggles, and `GogglesModel` holds what both have in common:
  how they sit on the caps and helmets, and the band. All peaked caps have the point `front` too. Rommel's cap wears the texture of the general's cap, with the anti-gas goggles by default.
- The steel helmets have five shapes, all built by `SteelHelmetModel`: M35 (rolled rim, early war helmet), M40 (pressed vent holes, all helmets with
  emblem), M42 (sharp, wider rim, the helmet without insignia and the one with gas mask), M42 under a camouflage cover, and the paratrooper M38 without the flared rim.
  They share one texture layout, so one colour sheet fits all of them.
- The creative tab shows every merged helmet with decals or goggles of its own again, as the standard helmet that already wears them (`ArmorType.getReadyMade`).
- The older helmet with goggles was merged into the helmet without insignia. Its old names give that helmet with `DustGoggles`, and its four classes name both: the two motorcycle riflemen always, the MG42 gunner in
  forest camouflage and the squad leader in winter dress.
- The older helmet with gas mask stays an item, because it has `SmokeProtection`, which an attachment does not give.
- Camouflage is a paintjob, not an attachment, because it covers the whole piece. 23 camouflage pieces were merged by cut into five: the helmet with a cover, the SS smock, the SS field tunic, the army
  smock and the trousers. The army Leibermuster tunic and the panzer Erbsenmuster tunic have a cut or insignia of their own and stay separate.

### Arm shields and cuff title

| Point | Attachments | Finding |
| --- | --- | --- |
| `sleeve_right` | Croatian, Spanish and French volunteers of the army, Russian Liberation Army | The army rule was the right upper arm. Some soldiers wore theirs on the left |
| `sleeve_left` | Danish, Estonian, French, Latvian, Russian and Ukrainian volunteers of the Waffen-SS, Walloons | The Waffen-SS wore it on the left, below the sleeve eagle. A captioned photo of the Walloon officer Jean Vermeire shows the shield on the left sleeve |
| `cuff_right` | Cuff title "Großdeutschland" | Army cuff titles were worn on the right |
| `cuff_left` | Cuff titles of the Leibstandarte and "New York" | The Waffen-SS wore cuff titles on the left. Only the ceremonial tunic and the American uniform have the point |
| `shoulder_straps` | Cipher "GD" | Belongs to the same division |

- 13 attachments, all 3D models with a small texture of their own. 55 tunics of army and Waffen-SS have the four points,
  except that the summer tunic with its rolled-up sleeves has no `cuff_right`.
- No tunic has a shield by default, because the tunics are the same for all units. The 204 classes and 13 teams name theirs, so officers
  with a peaked cap wear it too.
- The cuff title was the only marking of the Leibstandarte on the ceremonial guard tunic. Without it, the tunic is a general ceremonial one of
  the Waffen-SS. The guard's version stays ready-made in the creative tab. The normal version shows the band without the name.
- The Ukrainian shield shows runes. They are hidden in the normal version.
- On the army medic tunic the Walloon shield touches the red cross armband, as before.
- For 400 soldiers in view, a shield costs about 0.9 ms per frame, and cuff title and ciphers together about 1.3 ms.

### Emblems on caps

Eagles, cockades and skulls stay painted. Hardly any cap was worn without them, and the panzer skulls are to be left alone.
The piping of the army and Luftwaffe peaked caps takes the Waffenfarbe. The Luftwaffe cap keeps its painted silver by default. The five peaked
caps of the navy are one in blue and white, and the 12 officer attachments `RankNavy…` bring the gold embroidery of the visor.
The metal edelweiss of the mountain troops is an attachment at `left` of the field caps M38 and M43 (`EdelweissCapBadge`). Its cloth
versions are at `sleeve_right` of the tunics, in the place of an arm shield: `EdelweissSleeveBadge` of the army and
`EdelweissSleeveBadgeSpecialCorps`. The mountain troop classes of the Heer and Special Corps teams wear them.

### Colour variants

The number was too low: there are 75 further variants, not 66. All were compared by definition, model and image. A paintjob
is a complete image, so differences in braid, belt or pouches stay as they are.

| Pieces | Variants | Verdict |
| --- | --- | --- |
| Trousers: black, desert, forest, winter | 4 | Merge |
| Caps: field caps and peaked caps of army and SS | 16 | Merge |
| Steel helmets: plain, army, SS, goggles, gas mask | 15 | Merge. The desert helmet is a paintjob of the army helmet, the black one of the helmet without insignia |
| Black SS tunics | 20 | Merge. The black look stays as the paintjob "Black" |
| Other tunics: desert, forest, winter, coat in snow colours | 14 | Merge. Two tunics get two desert paintjobs, sand and olive |
| `GermanCoatLeutnantDesert` | 1 | Keep. In Africa he wears no Eastern Medal, and all paintjobs of a piece share its defaults |
| `GermanCoatLeutnantPanzerDesert`, `GermanCoatSchuetzePanzerDesert` | 2 | Keep, another cut. The first is now the second with a rank attachment |
| `GermanCoatSchuetzeWinter`, `GermanSpecialCoatSchuetzeWinter` | 2 | Keep, another cut |
| `GermanGreatCoatSchuetzeBlack` | 1 | Keep. It is an SS coat, the grey one belongs to the army. It has a field-grey paintjob of its own |

So 69 of 75 can be merged. The merge works as in phase 2, with hidden old items. The paintjobs are called Desert, Olive, Forest,
Winter and Black.

Service dates belong to the piece and not to its colour. The desert helmets therefore take the dates of the field-grey ones.
This also applies to `GermanStahlhelmDesert`.

### Steps

| Step | Content |
| --- | --- |
| 6a | Merge the variants that need no decal work (67). **Built** |
| 6b | Several layouts per piece, the new points, all awards, on all 69 officers' tunics and navy jackets. **Built** |
| 6c | Helmet decals, the early war helmet of the SS, then the last two helmets. **Built** |
| 6d | Arm shields and cuff title on the tunics, class lines. **Built** |
| 6d2 | The 12 foreign helmets and 5 foreign field caps merged into the standard ones. **Built** |
| 6e | Waffenfarbe as default attachment, and a test that classes name only what differs from the creative tab. **Built** |
| 6f | Plain shoulder straps without a Waffenfarbe, the navy ribbons as attachments, and the game check of old items, clicks and jetpack. **Built** |

Each step is finished when both texture versions match today's look, apart from the listed changes. A general then carries four
attachments, so the speed has to be measured again with many officers.

### Speed of the medals

Measured in the game (1.20.1, RTX 4080) with 400 generals up to 17 blocks away, with and without their four medals. A crowd of 100
stays at the limit of 120 frames per second either way.

| 400 generals | Without | With | Cost of the medals |
| --- | --- | --- | --- |
| At first | 12.0 to 12.5 ms per frame | 16.9 to 17.7 ms per frame | about 5 ms |
| Now | 12.1 ms per frame | 12.9 ms per frame | about 1 ms |

The medals look the same as before. Almost all of the time went into preparing the graphics card again for every 3D medal. Two changes
removed that:

- An attachment is drawn together with the armor piece it is on. Only the texture is switched.
- All medals share one texture, `wolffgermany_medals`, so that the medals of a soldier are one draw call instead of three. New medals
  go into its free space. A model takes its place there with the texture offsets of its boxes.

More medals per soldier therefore cost little. Leaving out models at a distance was not needed.

### Sources

- Decal orders of 1940 and 1943: [German Helmet Vault](https://germanhelmetvault.com/about-decals/)
- Palm on helmets: [WW2 Helmets](https://ww2helmets.com/the-afrika-korps-palm-tree-swastika/)
- Decals of foreign SS volunteers: [Weitze, dealer listing](https://www.weitze.com/militaria/40/Waffen_SS_Stahlhelm_M_42_mit_1_Emblem_fuer_auslaendische_Freiwillige__474940.html)
- French arm shield: [Legion of French Volunteers](https://en.wikipedia.org/wiki/Legion_of_French_Volunteers_Against_Bolshevism)
- Army arm shields on the right: [Medalbook](https://www.medalbook.com/germany-organizations/organizations-of-the-third-reich/german-army-heer/insignia/uniform-insignia/foreign-units-sleeve-insignia-7/german-army-croatia-sleeve-insignia-5),
  [Weitze](https://www.weitze.com/militaria/53/Wehrmacht_Heer_Aermelschild_der_kroatischen_Freiwilligen_in_der_Wehrmacht__172853.html)
- Cuff titles: [Cuff title](https://en.wikipedia.org/wiki/Cuff_title)
- Wearing and order of awards: [Hand Grenade Division](https://handgrenadedivision.com/germanuniforms/decorations.htm), [Iron Cross](https://en.wikipedia.org/wiki/Iron_Cross), [Eastern Medal](https://en.wikipedia.org/wiki/Eastern_Front_Medal)
- Number of Knight's Crosses: [Orders and medals](https://en.wikipedia.org/wiki/Orders,_decorations,_and_medals_of_Nazi_Germany)

## Risks

| Risk | Answer |
| --- | --- |
| Old items lose their colour or vanish | Hidden old items. Test with a copy of a real world before the merge |
| A piece is duplicated or lost while converting or clicking | Server decides. Unit tests for each path, including full inventories |
| Patches flicker on the garment or fail with shaders | Checked in the trial of phase 3, before textures are made |
| Insignia do not line up on some cuts | Layouts, and a sheet of all cuts to check by eye |
| Too many bots with attachments slow the game | Distance limit, and the measurement in phase 3 |
| Other packs name removed items | `Replaces` answers for the old names |

## Decisions

| # | Question | Proposal |
| --- | --- | --- |
| 1 | Which item survives the merge? | The feldgrau one. The plain name turns into steingrau, so nothing changes colour |
| 2 | How long do the hidden old items stay? | Permanently. They are invisible, and a chest may be opened years later |
| 3 | Are attachments only for looks? | Yes, except the jetpack |
| 4 | What does an attachment cost in survival? | A simple recipe for each, and always removable without loss. A bundled pack must also ship the recipe files, in `recipes/` and `recipe/`; `BundledArmorAttachmentsTest` checks them |
| 5 | Can players choose attachments in the class menu? | Decided: yes. Without a choice a player wears the defaults of the class |
| 6 | Does rank become an attachment later? | Leave it open until the Waffenfarbe trial has been seen |
| 7 | Do the medals keep their progression by rank? | Decided: yes, as default attachments |
| 8 | Do classes wear the default attachments? | Decided: yes, the same as in the creative tab |
| 9 | Which helmet decals are defaults? | Decided: the eagle or the runes. The party shield only on the early war helmet, national shields on the foreign helmets. Tricolour and palm are craftable |
| 10 | Merge the 69 variants? | Decided: yes. All 69 are merged |
| 11 | Which gear does a soldier wear? | Decided: tunics come with the gear of their rank as default attachments. A class names the pouches of its weapon, which take the place of the default at the same point |

## Checked last

- The feldgrau and steingrau textures are compared: 61 of 65 have the same outline, and no visible part differs in the other four. (The 82 old steingrau
  pieces share these 65, because some helmets are merged.)
- Phase 6: the navy tunics have the ribbon bar and the Iron Cross on the left side of the chest, as the sources say. No source found names the exact
  distance between ribbon bar, Iron Cross and war badge.
