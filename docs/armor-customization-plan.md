# Armour paintjobs and armour attachments: design

Written on 2026-12-27. **Status: the proposals are accepted. Part A, the armour paintjobs, is built and the 82 pairs of the
Germany pack are merged. Of Part B, the attachments, phase 3 is built with one trial tunic, the Heer Feldwebel field tunic.
Its looks, clicks and drawing speed are checked in the game. Phase 4 is built: 90 tunics take a Waffenfarbe and 32 SS tunics a
division tab. Phase 5 is built: 3D attachments, the attachments page of the paintjob table, and the jetpack in the shared
storage. Phases 4 and 5 are not yet looked at in the game. Phase 6 is open.**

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
| Helmet, cap | `front`, `left`, `right`, `cover` |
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
longer be needed. This is not part of the plan, but the format allows it.

## Textures

- A garment whose insignia become removable needs a clean image without them. This is the largest part of the work, and it has to be
  done by script and checked by eye for each cut.
- Every sensitive patch exists twice: a neutral one in the normal files and the historical one in the encrypted files. The same holds
  for names. The normal version of a sensitive tab is a plain tab without a symbol.
- Clean images must not reveal a symbol that the normal version hides.
- Position differences between cuts are handled by the layouts.

## Waffenfarbe and division tabs

- One item per branch, about ten to twelve, shared by all tunics with a mask.
- It colours the shoulder strap piping, and the collar patches where the cut has them. Generals have their own insignia and no
  `piping` point.
- Also without the point: the General Corps, Security Corps and naval artillery uniforms, the ceremonial guard tunic and those of
  named people, which had no changing branch colour, and the camouflage and paratrooper garments, which have no straps.
- All cuts share one mask for the piping and one for the cloth between the braids of staff officers. Masks of collar tabs
  leave out the rank wings, so each rank has its own.
- Where the collar sits differently in the encrypted texture, a mask of the same name and size in `encrypted/` replaces it.
- Rank stays part of the tunic for now.
- Classes with a role of their own wear its colour: medics, pioneers, motorcycle riflemen and staff officers.
- Division tabs are 17 image attachments on `collar` with two layouts, `field_tunic` and `panzer_jacket`. They cover the right
  collar tab of the SS tunics. Thirteen follow the official plate in the SS soldiers' calendar of 1945; the skull, the Estonian,
  the penal brigade and the early Latvian tab are added.
- No `collar` point: ranks with oak leaves on both collars, generals, and garments without collar tabs.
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
| 6 | Medals, decals, emblems. Review of the other 66 colour variants | Decided piece by piece |

Phases 1 and 2 belong together in one release. Otherwise, players could collect items that are merged shortly afterwards.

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
| 4 | What does an attachment cost in survival? | A simple recipe for each, and always removable without loss |
| 5 | Can players choose attachments in the class menu? | Not at first. The class sets them, and choosing can follow after phase 4 |
| 6 | Does rank become an attachment later? | Leave it open until the Waffenfarbe trial has been seen |

## Not checked yet

- The hidden old item and the patch drawing are designs. No prototype exists.
- The 82 pairs were compared by definition and image size, not one by one by eye. Six pairs have slightly different outlines.
- How many cuts need their own layout is not counted yet.
