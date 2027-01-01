package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.ClassAbility;
import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.flansmodultimate.common.guns.EnumAttachmentType;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.species.ClassSpecies;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.teams.ClassLimits;
import com.flansmodultimate.common.teams.editor.EditorCatalog;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/** Content-pack loadout definition used by the Teams system. */
@NoArgsConstructor
public class PlayerClass extends InfoType implements IPlayerClass
{
    private static final List<EquipmentSlot> ARMOUR_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final ItemlessTypeRegistry<PlayerClass> CLASSES = new ItemlessTypeRegistry<>("player class");

    @Getter
    private int unlockLevel;
    /** Prestige level a player needs before this class opens up, on top of the unlock rank. */
    @Getter
    private int requiredPrestigeLevel;
    /** Most players of one team who may use this class at once; negative for no limit. */
    @Getter
    private int classLimit = -1;
    /** Largest share of a team, in percent, that may use this class at once; negative for no limit. */
    @Getter
    private float classLimitPercent = -1F;
    @Getter
    private String skinOverride = StringUtils.EMPTY;
    /** Client-side location of the SkinOverride texture, before it is checked against the player model. */
    @Getter @Nullable
    private ResourceLocation skinOverrideTexture;
    @Getter
    private List<SkinOverrideVariant> skinOverrideVariants = List.of();
    private final Map<EquipmentSlot, String> armour = new LinkedHashMap<>();
    private ArmourVariants armourVariants = new ArmourVariants();
    private List<ArmourOption> armourOptions = List.of();
    private List<ClassAttachment> armourAttachments = List.of();
    /** The attachments and points {@code AttachmentChoice} lines leave to the player, or null for everything that fits. */
    @Nullable
    private List<String> attachmentChoice;
    /** Old class names this class stands in for, each with the uniform that class wore or an empty string. */
    private Map<String, String> replacedClasses = Map.of();
    private List<StartingItem> startingItems = List.of();
    @Getter
    private List<String> teamReferences = List.of();
    /** The {@code RequiresPack} lines: packs without which the class would lack its team, uniform or weapons. */
    private List<String> requiredPacks = List.of();
    private List<ItemStack> previewItems;
    /** The horse the class rides, or null for a class on foot. */
    @Nullable
    private HorseDefinition horse;
    /** Short name of the vehicle the class arrives in, or an empty string for none. */
    private String mount = StringUtils.EMPTY;
    /** What {@code AddAbility} lines grant, by the names they use */
    private List<ClassAbility> grantedAbilities = List.of();
    private ClassSpecies species = ClassSpecies.NONE;

    @Override
    public void load(TypeFile file)
    {
        super.load(file);
        if (!isUsable())
        {
            FlansLog.log.debug("Player class {} is left out, because it needs the content packs {}", originalShortName, requiredPacks);
            return;
        }
        uniqueShortName = CLASSES.register(this);
        if (!uniqueShortName.isEmpty())
            replacedClasses.forEach((oldName, uniform) -> CLASSES.replace(oldName, this, uniform));
    }

    boolean isUsable()
    {
        return requiredPacks.isEmpty() || isUsableWith(ContentManager.getContentPacks());
    }

    /** Whether every pack the class requires is among the installed ones, which are all known before the first definition is read. */
    boolean isUsableWith(Collection<? extends IContentProvider> installedPacks)
    {
        return requiredPacks.stream().allMatch(required -> installedPacks.stream().map(EditorCatalog::packKey).anyMatch(required::equalsIgnoreCase));
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        requiredPacks = readValuesInLines("RequiresPack", file, 1).orElse(List.of()).stream().map(values -> values[0]).distinct().toList();
        teamReferences = readValuesInLines("AddToTeam", file, 1).orElse(List.of()).stream().map(values -> values[0]).distinct().toList();
        unlockLevel = Math.max(0, readValue("UnlockLevel", unlockLevel, file));
        requiredPrestigeLevel = Math.max(0, readValue("RequiredPrestigeLevel", requiredPrestigeLevel, file));
        classLimit = Math.max(-1, readValue("ClassLimit", classLimit, file));
        classLimitPercent = readValue("ClassLimitPercent", classLimitPercent, file);
        classLimitPercent = readValue("ClassLimitPercentage", classLimitPercent, file);
        classLimitPercent = Float.isFinite(classLimitPercent) ? Math.max(-1F, Math.min(100F, classLimitPercent)) : -1F;
        // Legacy packs write skin names like "Zombie"; texture paths must be sanitized
        skinOverrideVariants = readValuesInLines("SkinOverride", file, 1).orElse(List.of()).stream().flatMap(Arrays::stream).map(ResourceUtils::sanitize).filter(StringUtils::isNotBlank).distinct()
            .map(name -> new SkinOverrideVariant(name, null)).toList();
        skinOverride = skinOverrideVariants.isEmpty() ? StringUtils.EMPTY : skinOverrideVariants.get(0).name();
        readArmour(file, EquipmentSlot.HEAD, "Hat", "Helmet");
        // Body is the spelling ArmorType has always accepted for the chest slot.
        readArmour(file, EquipmentSlot.CHEST, "Chest", "Top", "Body");
        readArmour(file, EquipmentSlot.LEGS, "Legs", "Bottom");
        readArmour(file, EquipmentSlot.FEET, "Shoes", "Boots");
        armourVariants = ArmourVariants.read(file);
        armourOptions = ArmourOption.read(file);
        armourAttachments = ClassAttachment.read(file);
        attachmentChoice = readValuesInLines("AttachmentChoice", file, 1).map(lines -> lines.stream().flatMap(Arrays::stream).filter(name -> !ArmourVariants.NONE.equalsIgnoreCase(name)).toList())
            .orElse(null);
        replacedClasses = readReplacements(file);

        List<StartingItem> parsed = new ArrayList<>();
        for (String[] values : readValuesInLines("AddItem", file, 1).orElse(List.of()))
        {
            int amount = parsePositive(values, 1, 1);
            int damage = parsePositive(values, 2, 0);
            int paintjob = 0;
            if (values.length > 3 && values[3].regionMatches(true, 0, "Paintjob=", 0, 9))
                paintjob = parsePositive(new String[]{values[3].substring(9)}, 0, 0);
            parsed.add(new StartingItem(values[0], amount, damage, paintjob));
        }
        startingItems = List.copyOf(parsed);
        previewItems = null;
        horse = HorseDefinition.read(file, originalShortName);
        mount = readValue("Mount", mount, file).trim();
        species = ClassSpecies.read(file, contentPack);
        grantedAbilities = readValuesInLines("AddAbility", file, 1).orElse(List.of()).stream().map(values -> new ClassAbility(values[0], Math.max(1, parsePositive(values, 1, 1)))).toList();
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        skinOverrideVariants = skinOverrideVariants.stream().map(skin -> new SkinOverrideVariant(skin.name(), loadTexture(skin.name(), this))).toList();
        skinOverrideTexture = skinOverrideVariants.isEmpty() ? null : skinOverrideVariants.get(0).texture();
    }

    /** Later names win, so a definition listing several spellings keeps the last one authored. */
    private void readArmour(TypeFile file, EquipmentSlot slot, String... names)
    {
        String value = null;
        for (String name : names)
            value = readValue(name, value, file);
        if (StringUtils.isNotBlank(value) && !"none".equalsIgnoreCase(value))
            armour.put(slot, value);
    }

    /** The {@code Replaces <old name> [<uniform>]} lines of a definition that took the place of others. */
    static Map<String, String> readReplacements(TypeFile file)
    {
        Map<String, String> result = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("Replaces", file, 1).orElse(List.of()))
            result.put(values[0], values.length > 1 ? values[1] : StringUtils.EMPTY);
        return result;
    }

    @Override
    public OptionalInt getClassSlots(int teamSize)
    {
        int capacity = ClassLimits.capacity(getClassLimit(), getClassLimitPercent(), teamSize);
        return capacity == ClassLimits.UNLIMITED ? OptionalInt.empty() : OptionalInt.of(capacity);
    }

    @Override
    public Optional<ClassHorse> getHorse()
    {
        return Optional.ofNullable(horse).map(definition -> definition.resolve(originalShortName));
    }

    @Override
    public Optional<String> getMount()
    {
        return getMountType().map(InfoType::getShortName);
    }

    /** The vehicle the class arrives in, if the definition names one that exists. */
    public Optional<DriveableType> getMountType()
    {
        if (mount.isEmpty())
            return Optional.empty();
        if (InfoType.getInfoType(mount, contentPack) instanceof DriveableType type)
            return Optional.of(type);
        FlansLog.log.warn("Unknown vehicle '{}' as the mount of player class {}", mount, originalShortName);
        return Optional.empty();
    }

    @Override
    public List<ClassAbility> getAbilities()
    {
        List<ClassAbility> result = new ArrayList<>(grantedAbilities.size());
        for (ClassAbility granted : grantedAbilities)
        {
            if (InfoType.getInfoType(granted.ability(), contentPack) instanceof AbilityType type)
                result.add(new ClassAbility(type.getShortName(), Math.min(granted.level(), type.getMaxLevel())));
            else
                FlansLog.log.warn("Unknown ability '{}' in player class {}", granted.ability(), originalShortName);
        }
        return List.copyOf(result);
    }

    @Override
    public List<ItemStack> createStartingItems()
    {
        List<ItemStack> result = new ArrayList<>(startingItems.size());
        for (StartingItem definition : startingItems)
        {
            ItemStack stack = createStack(definition);
            if (!stack.isEmpty())
                result.add(stack);
        }
        return result;
    }

    /**
     * Every Flan's type the class grants: its starting items, the attachments fitted to them and the armour of its first
     * uniform. Names that resolve to no content type, such as vanilla items, are left out.
     */
    public List<InfoType> getGrantedTypes()
    {
        Set<InfoType> types = new LinkedHashSet<>(getItemTypes());
        types.addAll(getArmourTypes(getDefaultUniform()));
        return List.copyOf(types);
    }

    /** The content behind the starting items and what is fitted to them, each in its paintjob, without the effort of making the items. */
    public List<PaintedType> getStartingTypes()
    {
        List<PaintedType> types = new ArrayList<>();
        for (StartingItem definition : startingItems)
        {
            String[] parts = definition.itemAndAttachments().split("\\+");
            for (int i = 0; i < parts.length; i++)
            {
                PaintedType painted = PaintedType.resolve(parts[i], contentPack);
                if (i == 0 && definition.paintjob() != 0 && painted != null && painted.type() instanceof PaintableType paintable)
                    painted = new PaintedType(paintable, paintable.getPaintjob(definition.paintjob()), painted.mergedName());
                if (painted != null)
                    types.add(painted);
            }
        }
        return types;
    }

    private Set<InfoType> getItemTypes()
    {
        Set<InfoType> types = new LinkedHashSet<>();
        for (StartingItem definition : startingItems)
            for (String part : definition.itemAndAttachments().split("\\+"))
            {
                InfoType type = PaintedType.resolveType(part, contentPack);
                if (type != null)
                    types.add(type);
            }
        return types;
    }

    private Set<InfoType> getArmourTypes(String variant)
    {
        Set<InfoType> types = new LinkedHashSet<>();
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            String id = armourVariants.armour(slot, variant, armour.get(slot));
            if (id != null)
                types.addAll(JetpackAttachment.getLoadoutTypes(id, contentPack));
        }
        return types;
    }

    /** What is worn together in each uniform of the class, as far as it is armor from content packs. */
    public List<List<ArmorType>> getOutfits()
    {
        List<String> uniforms = getArmourVariants().isEmpty() ? List.of(getDefaultUniform()) : getArmourVariants().stream().map(ArmourVariant::name).toList();
        return uniforms.stream().map(uniform -> getArmourTypes(uniform).stream().filter(ArmorType.class::isInstance).map(ArmorType.class::cast).toList()).toList();
    }

    /**
     * What keeps someone from using the class: the items it grants and the vehicle it arrives in that are not allowed and, when none of its uniforms
     * is allowed either, the pieces of the first one that are not. The same goes for species that are a worn armor.
     */
    public List<InfoType> getBlockedTypes(Predicate<InfoType> allowed)
    {
        Set<InfoType> blocked = new LinkedHashSet<>(getItemTypes());
        List<ArmourVariant> variants = getArmourVariants();
        if (variants.isEmpty() || variants.stream().noneMatch(variant -> isUniformAllowed(variant.name(), allowed)))
            blocked.addAll(getArmourTypes(getDefaultUniform()));
        blocked.addAll(getSpecies().getBlockedTypes(allowed));
        getMountType().ifPresent(blocked::add);
        blocked.removeIf(allowed);
        return List.copyOf(blocked);
    }

    public boolean isUniformAllowed(String variant, Predicate<InfoType> allowed)
    {
        return getArmourTypes(variant).stream().allMatch(allowed);
    }

    /** Cached server-side preview used by frequent scoreboard snapshots. */
    public List<ItemStack> createStartingItemPreviews()
    {
        if (previewItems == null)
            previewItems = createStartingItems().stream().map(ItemStack::copy).toList();
        return previewItems.stream().map(ItemStack::copy).toList();
    }

    private ItemStack createStack(StartingItem definition)
    {
        String[] parts = definition.itemAndAttachments().split("\\+");
        // Content pack shortnames are resolved first: an unqualified AddItem name means pack content in
        // every legacy pack, and a namespaced id such as "minecraft:stone" is never a shortname anyway.
        PaintedType painted = PaintedType.resolve(parts[0], contentPack);
        ItemStack stack = Optional.ofNullable(painted).map(piece -> piece.createStack(definition.amount(), definition.damage())).filter(piece -> !piece.isEmpty())
            .or(() -> ModUtils.getItemStack(parts[0], definition.amount(), definition.damage())).orElse(ItemStack.EMPTY);
        if (stack.isEmpty())
        {
            FlansLog.log.warn("Unknown starting item '{}' in player class {}", parts[0], originalShortName);
            return ItemStack.EMPTY;
        }

        if (stack.getItem() instanceof GunItem gunItem && parts.length > 1)
        {
            gunItem.getConfigType().checkForTags(stack);
            CompoundTag gunData = ItemStackData.copy(stack);
            CompoundTag attachments = gunData.getCompound(GunItem.NBT_ATTACHMENTS);
            int generic = 0;
            List<ItemStack> weaponParts = new ArrayList<>();
            for (int i = 1; i < parts.length; i++)
            {
                PaintedType paintedAttachment = PaintedType.resolve(parts[i], contentPack);
                ItemStack attachmentStack = paintedAttachment == null ? ItemStack.EMPTY : paintedAttachment.createStack();
                if (attachmentStack.isEmpty() || !(paintedAttachment.type() instanceof AttachmentType attachment))
                    continue;
                if (attachment.isPart())
                    weaponParts.add(attachmentStack);
                else
                    attachments.put(attachmentSlot(attachment.getEnumAttachmentType(), generic), ItemStackData.saveBuiltIn(attachmentStack));
                if (!attachment.isPart() && attachment.getEnumAttachmentType() == EnumAttachmentType.GENERIC)
                    generic++;
            }
            gunData.put(GunItem.NBT_ATTACHMENTS, attachments);
            ItemStackData.set(stack, gunData);
            for (ItemStack part : weaponParts)
                if (!gunItem.getConfigType().getWeaponParts().fit(stack, part))
                    FlansLog.log.warn("A part of '{}' in player class {} does not fit", definition.itemAndAttachments(), originalShortName);
            gunItem.getConfigType().getDefaultAmmo().flatMap(ModUtils::getItemStack).ifPresent(ammo -> gunItem.setBulletItemStack(stack, ammo, 0, ItemStackData.builtInRegistries()));
        }
        // A paintjob the name itself carries stays unless the line numbers another one.
        if (definition.paintjob() != 0 || painted == null || painted.paintjob() == null || painted.paintjob().isDefault())
            applyPaintjob(stack, definition.paintjob());
        return stack;
    }

    private static void applyPaintjob(ItemStack stack, int paintjob)
    {
        if (stack.getItem() instanceof IPaintableItem<?> paintableItem)
        {
            PaintableType paintableType = paintableItem.getPaintableType();
            paintableType.applyPaintjobToStack(stack, paintableType.getPaintjob(paintjob));
        }
    }

    private static String attachmentSlot(EnumAttachmentType type, int generic)
    {
        return switch (type)
        {
            case BARREL -> GunItem.NBT_BARREL;
            case SIGHTS -> GunItem.NBT_SCOPE;
            case STOCK -> GunItem.NBT_STOCK;
            case GRIP -> GunItem.NBT_GRIP;
            case GADGET -> GunItem.NBT_GADGET;
            case SLIDE -> GunItem.NBT_SLIDE;
            case PUMP -> GunItem.NBT_PUMP;
            case ACCESSORY -> GunItem.NBT_ACCESSORY;
            case GENERIC -> GunItem.NBT_GENERIC + generic;
        };
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot)
    {
        return getArmour(slot, getDefaultUniform());
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot, String variant)
    {
        ItemStack body = getSpeciesArmour(slot, variant);
        if (!body.isEmpty())
            return body;
        ArmourOption chosen = getChosenOption(slot, variant);
        return wearAttachments(chosen == null ? JetpackAttachment.createLoadoutArmor(getOwnPiece(slot, variant), contentPack) : chosen.createStack(), variant);
    }

    /** The species the class can make of its wearer. */
    public ClassSpecies getSpecies()
    {
        return species;
    }

    @Override
    public List<String> getSpeciesChoices()
    {
        return getSpecies().getChoices().stream().map(SpeciesChoice::text).toList();
    }

    /** What a wearer of a uniform is: the species the uniform names, if the class has it, else human. */
    public SpeciesChoice getSpecies(String uniform)
    {
        SpeciesChoice named = ArmourVariants.speciesOf(uniform);
        return named == null ? SpeciesChoice.HUMAN : getSpecies().choose(named, type -> true, null).orElse(SpeciesChoice.HUMAN);
    }

    /**
     * The uniform with a species drawn for its wearer.
     *
     * @param wish
     *            what the wearer chose; a species it names is kept if the class allows them that one
     */
    public String drawSpecies(String uniform, String wish, Predicate<InfoType> allowed, RandomSource random)
    {
        return ArmourVariants.withSpecies(uniform, getSpecies().choose(ArmourVariants.speciesOf(wish), allowed, random).orElse(null));
    }

    /** The uniform as a preview shows it: with the species it names, else with the first one the class draws. */
    public String showSpecies(String uniform)
    {
        SpeciesChoice shown = getSpecies().choose(ArmourVariants.speciesOf(uniform), type -> true, null).or(getSpecies()::getExample).orElse(null);
        return ArmourVariants.withSpecies(uniform, shown);
    }

    /** The armor that is the body of the species a uniform names, if it is worn in the slot. It takes the place of the class's own piece. */
    protected ItemStack getSpeciesArmour(EquipmentSlot slot, String uniform)
    {
        ArmorType body = getSpecies(uniform).findArmor();
        if (body == null || body.getArmorItemType().getSlot() != slot)
            return ItemStack.EMPTY;
        return ModUtils.getItemStack(body).map(piece -> wearAttachments(piece, uniform)).orElse(ItemStack.EMPTY);
    }

    /**
     * Puts the attachments the class wears with a uniform onto a piece, as far as they fit, and those the uniform names in their
     * place. Pieces of {@link #getArmour} have them already; a piece that comes from the team needs them.
     *
     * @return the same stack
     */
    public ItemStack wearAttachments(ItemStack piece, String uniform)
    {
        List<ClassAttachment> attachments = getArmourAttachments();
        if (piece.isEmpty())
            return piece;
        ArmourVariant variant = attachments.isEmpty() ? null : findVariant(uniform);
        for (ClassAttachment attachment : attachments)
        {
            ArmorAttachmentType type = attachment.fits(variant) ? attachment.resolve() : null;
            if (type != null)
                ArmorAttachments.equip(piece, type);
        }
        return wearChosenAttachments(piece, uniform);
    }

    /** Puts only the attachments a uniform names onto a piece. */
    protected ItemStack wearChosenAttachments(ItemStack piece, String uniform)
    {
        if (piece.getItem() instanceof CustomArmorItem item)
            getChosenAttachments(item.getConfigType(), item.getPaintjob(piece), uniform).forEach((point, chosen) -> ArmorAttachments.replace(piece, point, chosen));
        return piece;
    }

    /**
     * What a uniform puts on the points of a piece instead of what the class wears there, by point; an empty list leaves the point
     * bare. Names of attachments the class does not offer or the piece does not take are left out, and a point without any that is
     * right keeps what it has.
     */
    public Map<String, List<ArmorAttachmentType>> getChosenAttachments(ArmorType piece, @Nullable Paintjob paintjob, String uniform)
    {
        Map<String, List<String>> named = ArmourVariants.attachmentsOf(uniform).getOrDefault(piece.getArmorItemType().getSlot(), Map.of());
        Map<String, List<ArmorAttachmentType>> chosen = new LinkedHashMap<>();
        named.forEach((point, names) ->
        {
            List<ArmorAttachmentType> choices = getAttachmentChoices(piece, paintjob, point);
            List<ArmorAttachmentType> worn = names.stream().flatMap(name -> choices.stream().filter(choice -> choice.getShortName().equalsIgnoreCase(name))).distinct()
                .limit(piece.getAttachmentRoom(point)).toList();
            if (!choices.isEmpty() && (names.isEmpty() || !worn.isEmpty()))
                chosen.put(point, worn);
        });
        return chosen;
    }

    /**
     * What a player can put on a point of a piece in a paintjob: every attachment that fits it, from the content pack of the class or of the piece,
     * as far as the class leaves it to them. A jetpack is no such attachment. Without any choice the point cannot be bared either.
     */
    public List<ArmorAttachmentType> getAttachmentChoices(ArmorType piece, @Nullable Paintjob paintjob, String point)
    {
        if (!ArmourVariants.canName(point) || piece.getAttachmentRoom(point) == 0)
            return List.of();
        return InfoType.getInfoTypes().values().stream().filter(ArmorAttachmentType.class::isInstance).map(ArmorAttachmentType.class::cast).distinct()
            .filter(attachment -> attachment.getPoint().equals(point) && piece.takesAttachment(attachment, paintjob)
                && (Objects.equals(attachment.getContentPack(), contentPack) || Objects.equals(attachment.getContentPack(), piece.getContentPack())) && isAttachmentOffered(attachment))
            .sorted(Comparator.comparing(InfoType::getShortName)).toList();
    }

    /** Whether the {@code AttachmentChoice} lines leave an attachment to the player; a class without such lines leaves them all. */
    public boolean isAttachmentOffered(ArmorAttachmentType attachment)
    {
        return ArmourVariants.canName(attachment.getShortName())
            && (attachmentChoice == null || attachmentChoice.stream().anyMatch(name -> name.equalsIgnoreCase(attachment.getPoint()) || InfoType.getInfoType(name, contentPack) == attachment));
    }

    /** Every attachment the class wears, whichever uniforms it goes with. */
    public List<ClassAttachment> getArmourAttachments()
    {
        return armourAttachments;
    }

    @Nullable
    private ArmourVariant findVariant(String uniform)
    {
        String name = ArmourVariant.nameOf(uniform);
        return getArmourVariants().stream().filter(candidate -> candidate.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** The short name of the piece a uniform's variant names itself, or null when it names none for the slot. */
    @Nullable
    public String getOwnPiece(EquipmentSlot slot, String uniform)
    {
        return armourVariants.armour(slot, ArmourVariant.nameOf(uniform), armour.get(slot));
    }

    /** Every option of the class, whichever uniforms it goes with. */
    public List<ArmourOption> getArmourOptions()
    {
        return armourOptions;
    }

    /** What someone in a uniform can wear in a slot instead of the uniform's own piece, in definition order. */
    public List<ArmourOption> getArmourOptions(EquipmentSlot slot, String uniform)
    {
        List<ArmourOption> options = getArmourOptions();
        if (options.isEmpty())
            return options;
        ArmourVariant variant = findVariant(uniform);
        String own = getOwnPiece(slot, uniform);
        return options.stream().filter(option -> option.slot() == slot && option.fits(variant) && !PaintedType.isSame(option.piece(), own, contentPack)).toList();
    }

    /** The option a uniform names for a slot, or null when it names none or one that does not fit. */
    @Nullable
    public ArmourOption getChosenOption(EquipmentSlot slot, String uniform)
    {
        String piece = ArmourVariants.piecesOf(uniform).get(slot);
        return piece == null ? null : getArmourOptions(slot, uniform).stream().filter(option -> option.piece().equalsIgnoreCase(piece)).findFirst().orElse(null);
    }

    @Override
    public boolean usesTeamArmour(EquipmentSlot slot, String variant)
    {
        ArmourOption chosen = getChosenOption(slot, variant);
        return chosen == null ? !armourVariants.leavesEmpty(slot, ArmourVariant.nameOf(variant)) : !chosen.leavesEmpty();
    }

    @Override
    public List<ArmourVariant> getArmourVariants()
    {
        return armourVariants.list();
    }

    /** The name of the first variant, or an empty string for a class without variants. */
    public String getDefaultUniform()
    {
        List<ArmourVariant> variants = getArmourVariants();
        return variants.isEmpty() ? StringUtils.EMPTY : variants.get(0).name();
    }

    /**
     * The variant someone puts on: the one they wish for, else one of the set their team is issued, else any. Of each,
     * those that are allowed come first, so an era window can narrow the choice without closing the class. Pieces the
     * wish names are kept as far as they fit; a random choice without any draws them as {@link ArmourOption#bots} allows.
     * Attachments the wish names are kept as far as the class offers them, and never drawn. A species is kept if the class has it, or
     * drawn with a random choice.
     *
     * @param wish
     *            a variant or set the wearer chose, with or without pieces, or an empty string
     * @param issued
     *            the uniform set of the team, or an empty string
     * @param random
     *            picks among the variants that are equally right, and pieces; null for the first variant as it is
     * @return the name of a variant, empty for a class without variants, with the pieces worn instead of its own, the
     *         attachments chosen for them and the species of the wearer
     */
    public String chooseUniform(String wish, String issued, Predicate<InfoType> allowed, @Nullable RandomSource random)
    {
        String variant = chooseVariant(ArmourVariant.nameOf(wish), issued, allowed, random);
        String clothes = ArmourVariants.uniform(variant, choosePieces(variant, ArmourVariants.piecesOf(wish), allowed, random), chooseAttachments(wish, allowed));
        return ArmourVariants.withSpecies(clothes, getSpecies().choose(ArmourVariants.speciesOf(wish), allowed, random).orElse(null));
    }

    private Map<EquipmentSlot, String> choosePieces(String variant, Map<EquipmentSlot, String> wish, Predicate<InfoType> allowed, @Nullable RandomSource random)
    {
        if (getArmourOptions().isEmpty())
            return Map.of();
        if (wish.isEmpty())
            return random == null ? Map.of() : drawPieces(variant, allowed, random);
        String wished = ArmourVariants.uniform(variant, wish);
        Map<EquipmentSlot, String> pieces = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            ArmourOption chosen = getChosenOption(slot, wished);
            if (chosen != null && chosen.isAllowed(allowed))
                pieces.put(slot, chosen.piece());
        }
        return pieces;
    }

    /**
     * The attachments of a wish that exist, go to the point they are named for, and are offered and allowed. Whether they fit shows
     * only on the piece, which can come from the team.
     */
    private Map<EquipmentSlot, Map<String, List<String>>> chooseAttachments(String wish, Predicate<InfoType> allowed)
    {
        Map<EquipmentSlot, Map<String, List<String>>> attachments = ArmourVariants.attachmentsOf(wish);
        for (Map<String, List<String>> points : attachments.values())
        {
            points.entrySet().removeIf(entry -> !entry.getValue().isEmpty() && entry.getValue().stream().noneMatch(name -> isChoosable(name, entry.getKey(), allowed)));
            points.replaceAll((point, names) -> names.stream().filter(name -> isChoosable(name, point, allowed)).toList());
        }
        return attachments;
    }

    private boolean isChoosable(String name, String point, Predicate<InfoType> allowed)
    {
        return InfoType.getInfoType(name.toLowerCase(Locale.ROOT)) instanceof ArmorAttachmentType attachment && attachment.getPoint().equals(point) && isAttachmentOffered(attachment) && allowed.test(attachment);
    }

    /** Draws each slot on its own, then takes back every piece whose company is missing, until what is left goes together. */
    private Map<EquipmentSlot, String> drawPieces(String variant, Predicate<InfoType> allowed, RandomSource random)
    {
        Map<EquipmentSlot, ArmourOption> drawn = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            List<ArmourOption> options = getArmourOptions(slot, variant).stream().filter(option -> option.bots() && option.isAllowed(allowed)).toList();
            int pick = options.isEmpty() ? 0 : random.nextInt(options.size() + 1);
            if (pick > 0)
                drawn.put(slot, options.get(pick - 1));
        }
        boolean changed;
        do
        {
            changed = drawn.values().removeIf(option -> !hasCompany(option, variant, drawn));
        }
        while (changed);
        Map<EquipmentSlot, String> pieces = new EnumMap<>(EquipmentSlot.class);
        drawn.forEach((slot, option) -> pieces.put(slot, option.piece()));
        return pieces;
    }

    private boolean hasCompany(ArmourOption option, String variant, Map<EquipmentSlot, ArmourOption> worn)
    {
        return option.botsWith().isEmpty() || ARMOUR_SLOTS.stream().filter(slot -> slot != option.slot())
            .map(slot -> worn.containsKey(slot) ? worn.get(slot).piece() : getOwnPiece(slot, variant)).anyMatch(piece -> option.botsWith().stream().anyMatch(name -> PaintedType.isSame(name, piece, contentPack)));
    }

    private String chooseVariant(String wish, String issued, Predicate<InfoType> allowed, @Nullable RandomSource random)
    {
        List<ArmourVariant> variants = getArmourVariants();
        List<List<ArmourVariant>> preferences = new ArrayList<>();
        for (List<ArmourVariant> candidates : List.of(ArmourVariants.matching(variants, wish), ArmourVariants.matching(variants, issued), variants))
            if (!candidates.isEmpty())
                preferences.add(candidates);
        if (preferences.isEmpty())
            return StringUtils.EMPTY;
        for (List<ArmourVariant> candidates : preferences)
        {
            List<ArmourVariant> fitting = candidates.stream().filter(variant -> isUniformAllowed(variant.name(), allowed)).toList();
            if (!fitting.isEmpty())
                return pick(fitting, random);
        }
        return pick(preferences.get(0), random);
    }

    @Override
    public String chooseUniform(String wish, String issued, @Nullable RandomSource random)
    {
        return chooseUniform(wish, issued, type -> true, random);
    }

    private static String pick(List<ArmourVariant> variants, @Nullable RandomSource random)
    {
        return variants.get(random == null ? 0 : random.nextInt(variants.size())).name();
    }

    /** The reference that saves this class together with a uniform, see {@link ArmourVariants}. */
    public String getReference(String uniform)
    {
        return ArmourVariants.reference(getShortName(), uniform);
    }

    /** Original content names keep translation keys independent of registry collision aliases. */
    @Override
    public String getNameTranslationKey()
    {
        return StringUtils.isBlank(originalShortName) ? StringUtils.EMPTY : "class.flansmod." + originalShortName.toLowerCase(Locale.ROOT);
    }

    public static java.util.Collection<PlayerClass> values()
    {
        return EditorCatalog.current().classes(CLASSES.values());
    }

    public static Collection<PlayerClass> packValues()
    {
        return CLASSES.values();
    }

    /** Explicit slot templates are only used by edited kits; legacy packs keep ordered insertion. */
    public Map<Integer, ItemStack> createStartingInventory()
    {
        return Map.of();
    }

    /**
     * Resolves a class by the unique name {@link #getShortName()} reports, by a reference that adds a uniform to it, or
     * by the name of a class it replaces.
     */
    @Nullable
    public static PlayerClass getPlayerClass(@Nullable String id)
    {
        String base = ArmourVariants.baseOf(id);
        return EditorCatalog.current().playerClass(base, CLASSES.get(base));
    }

    /** The pack class that took the place of a class of that name, or null when none did or the class is still loaded. */
    @Nullable
    public static PlayerClass getReplacement(String oldName)
    {
        var replacement = CLASSES.replacementOf(oldName);
        return replacement == null ? null : replacement.type();
    }

    /** The uniform a class reference stands for, whether written behind a {@code #} or meant by an old class name; blank for none. */
    public static String uniformOf(@Nullable String reference)
    {
        String uniform = ArmourVariants.uniformOf(reference);
        var replacement = uniform.isEmpty() ? CLASSES.replacementOf(reference) : null;
        return replacement == null ? uniform : replacement.uniform();
    }

    /** Every class by its short name, each followed by its references in the uniforms and as the species it has a choice of, for command suggestions. */
    public static Stream<String> references()
    {
        return values().stream().flatMap(playerClass -> Stream.of(Stream.of(playerClass.getShortName()),
            playerClass.getArmourVariants().stream().map(variant -> playerClass.getReference(variant.name())),
            playerClass.getSpecies().getChoices().stream().map(choice -> playerClass.getReference(ArmourVariants.withSpecies(StringUtils.EMPTY, choice)))).flatMap(Function.identity()));
    }

    /** Resolves a class named inside {@code provider}, such as the {@code AddClass} line of a team. */
    @Nullable
    public static PlayerClass getPlayerClass(@Nullable String id, @Nullable IContentProvider provider)
    {
        return EditorCatalog.current().playerClass(id, CLASSES.get(id, provider));
    }

    private static int parsePositive(String[] values, int index, int fallback)
    {
        if (index >= values.length)
            return fallback;
        try
        {
            return Math.max(0, Integer.parseInt(values[index]));
        }
        catch (NumberFormatException ignored)
        {
            return fallback;
        }
    }

    private record StartingItem(String itemAndAttachments, int amount, int damage, int paintjob)
    {}
}
