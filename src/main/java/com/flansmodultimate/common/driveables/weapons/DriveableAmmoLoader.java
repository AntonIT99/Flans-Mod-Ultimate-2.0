package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Fills a driveable's weapon inventory with the ammunition its own definition implies.
 *
 * <p>
 * Every choice is read back through the accessors the firing path uses, so what is
 * loaded here is what the driveable will actually accept and fire. Three banks are
 * covered, each resolved independently:
 * </p>
 *
 * <ul>
 * <li>the gun ammunition slots, one per mounted pilot gun and per passenger gunner
 * seat, filled with that gun's own default ammunition exactly as a held gun is;</li>
 * <li>the bomb slots, when the driveable declares a bomb or mine weapon bank;</li>
 * <li>the missile slots, which are the same slots a tank's definition calls shell
 * slots, when it declares a missile or shell weapon bank.</li>
 * </ul>
 *
 * <p>
 * Nothing here consumes items: this exists for the operator command, which hands out
 * ammunition the way {@code /defaultammo} does, and for the creative buttons of the
 * driveable inventory. {@link CarriedAmmoLoader} loads what a player carries.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableAmmoLoader
{
    /** Bomb and mine rounds share one bank; missile and shell rounds share the other. */
    private static final List<EnumWeaponType> BOMB_BANK = List.of(EnumWeaponType.BOMB, EnumWeaponType.MINE);
    private static final List<EnumWeaponType> MISSILE_BANK = List.of(EnumWeaponType.MISSILE, EnumWeaponType.SHELL);

    /** One bank's outcome, already reduced to what an operator needs to read. */
    public record BankReport(String label, int slots, @Nullable String ammoName, int loaded, int toppedUp, int replaced, int kept, @Nullable String problem)
    {
        public int changed()
        {
            return loaded + toppedUp + replaced;
        }
    }

    /**
     * @param banks
     *            every bank considered, in the order it should be printed
     * @param displaced
     *            ammunition taken out to make room, to be returned to the operator
     */
    public record LoadReport(List<BankReport> banks, List<ItemStack> displaced)
    {
        public int changedSlots()
        {
            return banks.stream().mapToInt(BankReport::changed).sum();
        }

        public boolean isEmpty()
        {
            return banks.isEmpty();
        }
    }

    /**
     * Loads {@code data} in place.
     *
     * @param requested
     *            ammunition the operator named explicitly, or null to use each
     *            bank's own default. A named round also replaces ammunition
     *            already loaded; a default one never does.
     */
    public static LoadReport load(DriveableType type, DriveableData data, @Nullable ShootableType requested)
    {
        List<BankReport> banks = new ArrayList<>();
        List<ItemStack> displaced = new ArrayList<>();

        loadGunSlots(type, data, slotRange(0, data.getNumAmmoSlots()), requested, requested != null, banks, displaced);
        loadWeaponBank(type, data, requested, requested != null, banks, displaced, true);
        loadWeaponBank(type, data, requested, requested != null, banks, displaced, false);
        loadMechaHandGunSupply(type, data, requested, banks);

        return new LoadReport(List.copyOf(banks), List.copyOf(displaced));
    }

    /**
     * Loads every weapon with its default rounds. Rounds already loaded are topped up, whatever their kind, and only
     * exchanged for the defaults with {@code replace}; exchanged rounds are gone.
     */
    public static void loadAllDefaults(DriveableType type, DriveableData data, boolean replace)
    {
        loadGunDefaults(type, data, 0, data.getNumAmmoSlots(), replace);
        loadBankDefaults(type, data, true, replace);
        loadBankDefaults(type, data, false, replace);
        loadMechaHandGunSupply(type, data, null, new ArrayList<>());
    }

    /** {@link #loadAllDefaults} for {@code count} gun ammunition slots from {@code firstSlot} on. */
    public static void loadGunDefaults(DriveableType type, DriveableData data, int firstSlot, int count, boolean replace)
    {
        if (!replace)
            topUpLoaded(data, data.getAmmoInventoryStart() + firstSlot, count);
        loadGunSlots(type, data, slotRange(firstSlot, count), null, replace, new ArrayList<>(), new ArrayList<>());
    }

    /** {@link #loadAllDefaults} for the bomb slots or the missile slots. */
    public static void loadBankDefaults(DriveableType type, DriveableData data, boolean bombBank, boolean replace)
    {
        if (!replace)
            topUpLoaded(data, bankStart(data, bombBank), bankSize(data, bombBank));
        loadWeaponBank(type, data, null, replace, new ArrayList<>(), new ArrayList<>(), bombBank);
    }

    /** The inventory slots among these gun slots, counted from the first gun slot, whose gun takes the round. */
    public static List<Integer> gunSlotsFor(DriveableType type, DriveableData data, List<Integer> gunSlots, ShootableType round)
    {
        return gunSlots.stream().filter(slot ->
        {
            GunType gun = type.getGunTypeForAmmoSlot(slot);
            return gun != null && gun.getAmmoTypes().contains(round);
        }).map(slot -> data.getAmmoInventoryStart() + slot).toList();
    }

    /** The inventory slots of these bomb or missile slots, counted from the bank's first one, or none if the bank does not take the round. */
    public static List<Integer> bankSlotsFor(DriveableType type, DriveableData data, boolean bombBank, int firstSlot, int count, ShootableType round)
    {
        return isBankChoice(type, bombBank, round) ? slotRange(bankStart(data, bombBank) + firstSlot, count) : List.of();
    }

    /**
     * Fills these inventory slots with full stacks of the round, made from nothing.
     *
     * @return the other rounds taken out of the slots
     */
    public static List<ItemStack> loadRound(DriveableData data, List<Integer> slots, ShootableType round)
    {
        List<ItemStack> displaced = new ArrayList<>();
        fill(data, round.getName(), slots, round, true, displaced);
        return displaced;
    }

    /** The rounds a player may pick for a mounted gun, those of the driveable's own content pack first. */
    public static List<ShootableType> gunChoices(DriveableType type, GunType gunType)
    {
        return gunType.getAmmoTypes().stream().distinct().sorted(Comparator.comparing(round -> !samePack(type, round))).toList();
    }

    /**
     * The rounds a player may pick for the bomb or missile slots: the ones the driveable declares first, then, when it
     * accepts everything, the others of its own content pack and at last those of all other packs.
     */
    public static List<ShootableType> bankChoices(DriveableType type, boolean bombBank)
    {
        Set<ShootableType> choices = new LinkedHashSet<>(type.getAmmoTypes());
        if (type.isAcceptAllAmmo())
            ShootableType.registeredAmmoTypes().stream().sorted(Comparator.comparing(round -> !samePack(type, round))).forEach(choices::add);
        return choices.stream().filter(round -> isBankChoice(type, bombBank, round)).toList();
    }

    /** Only the kinds of round the driveable's weapons fire are offered, or every kind of the bank if it declares no such weapon. */
    static boolean isBankChoice(DriveableType type, boolean bombBank, ShootableType round)
    {
        if (!(round instanceof BulletType bullet) || !type.isValidAmmo(bullet))
            return false;
        List<EnumWeaponType> bank = bombBank ? BOMB_BANK : MISSILE_BANK;
        List<EnumWeaponType> fired = bank.stream().filter(weapon -> weapon == type.weaponType(false) || weapon == type.weaponType(true)).toList();
        return (fired.isEmpty() ? bank : fired).contains(bullet.getWeaponType());
    }

    /**
     * Whether an ammunition slot takes the item: only what its mounted gun or its weapon bank can fire. A gun slot without
     * a gun has nothing to compare with and is left to {@code FilterAmmunitionInput}.
     *
     * @param slot
     *            the inventory slot, which has to be one of the ammunition slots
     */
    public static boolean acceptsInSlot(DriveableType type, DriveableData data, int slot, ItemStack stack)
    {
        return acceptsInSlot(type, data, slot, stack.getItem() instanceof ShootableItem item ? item.getConfigType() : null);
    }

    /** @param round the round to put into the slot, or null for an item that is no ammunition */
    static boolean acceptsInSlot(DriveableType type, DriveableData data, int slot, @Nullable ShootableType round)
    {
        if (slot >= data.getBombInventoryStart())
            return round != null && isBankChoice(type, slot < data.getMissileInventoryStart(), round);
        int gunSlot = slot - data.getAmmoInventoryStart();
        if (type.getGunTypeForAmmoSlot(gunSlot) == null)
            return round != null || !type.isFilterAmmunition();
        return type.isValidGunAmmo(gunSlot, round);
    }

    private static List<Integer> slotRange(int first, int count)
    {
        return IntStream.range(first, first + count).boxed().toList();
    }

    private static int bankSize(DriveableData data, boolean bombBank)
    {
        return bombBank ? data.getNumBombSlots() : data.getNumMissileSlots();
    }

    private static int bankStart(DriveableData data, boolean bombBank)
    {
        return bombBank ? data.getBombInventoryStart() : data.getMissileInventoryStart();
    }

    private static void topUpLoaded(DriveableData data, int start, int count)
    {
        for (int slot = start; slot < start + count; slot++)
        {
            if (data.getItem(slot).getItem() instanceof ShootableItem item)
                fill(data, "", List.of(slot), item.getConfigType(), false, new ArrayList<>());
        }
    }

    /**
     * Every round this driveable could be loaded with, for the command's ammunition argument.
     * Offering anything else would only produce a refusal, so this mirrors what {@link #load}
     * itself accepts: each mounted gun's own list, plus whatever the weapon banks take.
     */
    public static Set<ShootableType> loadableAmmo(DriveableType type, DriveableData data)
    {
        Set<ShootableType> ammo = new LinkedHashSet<>();
        for (int slot = 0; slot < data.getNumAmmoSlots(); slot++)
        {
            GunType gunType = data.isAmmoSlotIdle(slot) ? null : type.getGunTypeForAmmoSlot(slot);
            if (gunType != null)
                ammo.addAll(gunType.getAmmoTypes());
        }
        if (type instanceof MechaType)
        {
            for (EnumMechaSlotType handSlot : List.of(EnumMechaSlotType.LEFT_TOOL, EnumMechaSlotType.RIGHT_TOOL))
            {
                if (data.getMechaAddon(handSlot).getItem() instanceof GunItem gunItem)
                    ammo.addAll(gunItem.getConfigType().getAmmoTypes());
            }
        }

        Set<EnumWeaponType> banks = new LinkedHashSet<>();
        if (data.getNumBombSlots() > 0)
            banks.addAll(bankWeaponTypes(type.weaponType(false), type.weaponType(true), true));
        if (data.getNumMissileSlots() > 0)
            banks.addAll(bankWeaponTypes(type.weaponType(false), type.weaponType(true), false));
        if (banks.isEmpty())
            return ammo;

        for (BulletType declared : type.getAmmoTypes())
        {
            if (banks.contains(declared.getWeaponType()))
                ammo.add(declared);
        }
        if (type.isAcceptAllAmmo())
        {
            for (ShootableType candidate : ShootableType.registeredAmmoTypes())
            {
                if (candidate instanceof BulletType bulletType && banks.contains(bulletType.getWeaponType()) && type.isValidAmmo(bulletType))
                    ammo.add(candidate);
            }
        }
        return ammo;
    }

    /** Every distinct default round needed by the driveable's installed weapons, plus every declared round of each ordnance bank's kind. */
    public static Set<ShootableType> defaultAmmo(DriveableType type, DriveableData data)
    {
        Set<ShootableType> ammo = new LinkedHashSet<>();
        for (int slot = 0; slot < data.getNumAmmoSlots(); slot++)
        {
            GunType gunType = data.isAmmoSlotIdle(slot) ? null : type.getGunTypeForAmmoSlot(slot);
            if (gunType != null)
                Optional.ofNullable(gunAmmo(type, gunType, null)).ifPresent(ammo::add);
        }
        if (type instanceof MechaType)
        {
            for (EnumMechaSlotType handSlot : List.of(EnumMechaSlotType.LEFT_TOOL, EnumMechaSlotType.RIGHT_TOOL))
            {
                if (data.getMechaAddon(handSlot).getItem() instanceof GunItem gunItem)
                    Optional.ofNullable(gunAmmo(type, gunItem.getConfigType(), null)).ifPresent(ammo::add);
            }
        }
        if (data.getNumBombSlots() > 0)
        {
            ShootableType bombs = resolveBankAmmo(type, bankWeaponTypes(type.weaponType(false), type.weaponType(true), true));
            if (bombs != null)
                ammo.addAll(declaredMix(type, bombs));
        }
        if (data.getNumMissileSlots() > 0)
        {
            ShootableType missiles = resolveBankAmmo(type, bankWeaponTypes(type.weaponType(false), type.weaponType(true), false));
            if (missiles != null)
                ammo.addAll(declaredMix(type, missiles));
        }
        return ammo;
    }

    /** Default round of exactly the selected driver bank, without creating or filling an inventory. */
    public static Optional<ShootableType> defaultBankAmmo(DriveableType type, boolean secondary)
    {
        return defaultBankAmmoChoices(type, secondary).stream().findFirst();
    }

    /**
     * Every round the selected driver bank is issued with by default, the one {@link #defaultBankAmmo} returns first.
     *
     * <p>
     * A gun bank lists each mounted gun's own default round followed by the rest of what that gun takes, so that a
     * cannon offering armour-piercing and high-explosive shells presents both. A bomb, mine, missile or shell bank lists
     * the driveable's own declared ordnance of the bank's kind, in the order the definition states it. A bank that
     * declares no ordnance at all keeps the single {@code AcceptAllAmmo} fallback, so that an accept-all driveable is
     * never handed every round registered on the server.
     * </p>
     *
     * @return the rounds, without duplicates, or an empty list for a bank without ammunition
     */
    public static List<ShootableType> defaultBankAmmoChoices(DriveableType type, boolean secondary)
    {
        EnumWeaponType weapon = type.weaponType(secondary);
        if (weapon == EnumWeaponType.NONE)
            return List.of();
        if (weapon == EnumWeaponType.GUN)
            return gunBankAmmoChoices(type, secondary);
        return bankAmmoChoices(type, List.of(weapon));
    }

    /** Each mounted pilot gun's default round first, then the other rounds that gun takes, gun by gun. */
    private static List<ShootableType> gunBankAmmoChoices(DriveableType type, boolean secondary)
    {
        Set<ShootableType> ammo = new LinkedHashSet<>();
        List<GunType> guns = type.shootPoints(secondary).stream().filter(point -> point.getRootPos() instanceof PilotGun).map(point -> ((PilotGun) point.getRootPos()).getType())
            .filter(Objects::nonNull).toList();
        for (GunType gun : guns)
        {
            Optional.ofNullable(gunAmmo(type, gun, null)).ifPresent(ammo::add);
            ammo.addAll(gun.getAmmoTypes());
        }
        return ownPackFirst(type, ammo);
    }

    /** The rounds from the driveable's own content pack, in order, or all of them when the pack has none. */
    private static List<ShootableType> ownPackFirst(DriveableType type, Collection<ShootableType> ammo)
    {
        List<ShootableType> ownPack = ammo.stream().filter(round -> samePack(type, round)).toList();
        return ownPack.isEmpty() ? List.copyOf(ammo) : ownPack;
    }

    /** The declared ordnance of the bank's kinds, in definition order, or the single accept-all fallback. */
    private static List<ShootableType> bankAmmoChoices(DriveableType type, List<EnumWeaponType> candidates)
    {
        Set<ShootableType> ammo = new LinkedHashSet<>();
        for (EnumWeaponType weapon : candidates)
        {
            for (BulletType declared : type.getAmmoTypes())
            {
                if (declared.getWeaponType() == weapon)
                    ammo.add(declared);
            }
        }
        if (!ammo.isEmpty())
            return ownPackFirst(type, ammo);
        ShootableType fallback = resolveBankAmmo(type, candidates);
        return fallback == null ? List.of() : List.of(fallback);
    }

    /**
     * Whether the selected driver bank can fire the round: one of its mounted guns takes it, or the bank's own ordnance is of
     * its kind and the driveable lists it.
     */
    public static boolean bankAccepts(DriveableType type, boolean secondary, ShootableType ammo)
    {
        EnumWeaponType weapon = type.weaponType(secondary);
        if (weapon == EnumWeaponType.NONE)
            return false;
        if (weapon == EnumWeaponType.GUN)
            return type.shootPoints(secondary).stream().filter(point -> point.getRootPos() instanceof PilotGun).map(point -> ((PilotGun) point.getRootPos()).getType()).filter(Objects::nonNull)
                .anyMatch(gun -> gun.getAmmoTypes().contains(ammo));
        return ammo instanceof BulletType bullet && type.isValidAmmo(bullet, weapon);
    }

    /** The inventory slots that feed a weapon able to fire the round, in inventory order. */
    public static List<Integer> slotsFor(DriveableType type, DriveableData data, ShootableType ammo)
    {
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < data.getNumAmmoSlots(); slot++)
        {
            GunType gunType = data.isAmmoSlotIdle(slot) ? null : type.getGunTypeForAmmoSlot(slot);
            if (gunType != null && gunType.getAmmoTypes().contains(ammo))
                slots.add(data.getAmmoInventoryStart() + slot);
        }
        for (boolean bombBank : List.of(true, false))
        {
            int size = bombBank ? data.getNumBombSlots() : data.getNumMissileSlots();
            if (size <= 0 || acceptRequestedBankAmmo(type, bankWeaponTypes(type.weaponType(false), type.weaponType(true), bombBank), ammo) == null)
                continue;
            int start = bombBank ? data.getBombInventoryStart() : data.getMissileInventoryStart();
            for (int index = 0; index < size; index++)
                slots.add(start + index);
        }
        return slots;
    }

    /** How full the slots are that feed the driveable's weapons, from 0 to 1; empty when nothing can be loaded into it. */
    public static OptionalDouble filledShare(DriveableType type, DriveableData data)
    {
        Set<Integer> slots = new LinkedHashSet<>();
        for (int slot = 0; slot < data.getNumAmmoSlots(); slot++)
        {
            GunType gunType = data.isAmmoSlotIdle(slot) ? null : type.getGunTypeForAmmoSlot(slot);
            if (gunType != null && gunAmmo(type, gunType, null) != null)
                slots.add(data.getAmmoInventoryStart() + slot);
        }
        for (boolean bombBank : List.of(true, false))
        {
            int size = bombBank ? data.getNumBombSlots() : data.getNumMissileSlots();
            if (size <= 0 || resolveBankAmmo(type, bankWeaponTypes(type.weaponType(false), type.weaponType(true), bombBank)) == null)
                continue;
            int start = bombBank ? data.getBombInventoryStart() : data.getMissileInventoryStart();
            for (int index = 0; index < size; index++)
                slots.add(start + index);
        }
        return slots.stream().mapToDouble(slot -> filledShare(data.getItem(slot), data.getMaxStackSize())).average();
    }

    private static double filledShare(ItemStack stack, int inventoryLimit)
    {
        if (stack.isEmpty())
            return 0D;
        double rounds = ShootableItem.getRoundsRemaining(stack) / (double) Math.max(1, ShootableItem.getMaxRounds(stack));
        return filledShare(stack.getCount(), Math.min(stack.getMaxStackSize(), inventoryLimit), rounds);
    }

    /** The share of a stack that is left, only the item in use being part empty. */
    static double filledShare(int count, int limit, double roundsLeft)
    {
        return Math.min(1D, (count - 1 + Math.max(0D, Math.min(1D, roundsLeft))) / Math.max(1, limit));
    }

    /** One report line per distinct mounted gun, however many slots feed it. */
    private static void loadGunSlots(DriveableType type, DriveableData data, List<Integer> ammoSlots, @Nullable ShootableType requested, boolean replace, List<BankReport> banks,
        List<ItemStack> displaced)
    {
        Map<GunType, List<Integer>> slotsByGun = new LinkedHashMap<>();
        List<Integer> unmounted = new ArrayList<>();
        for (int slot : ammoSlots)
        {
            if (data.isAmmoSlotIdle(slot))
                continue;
            GunType gunType = type.getGunTypeForAmmoSlot(slot);
            if (gunType == null)
                unmounted.add(slot);
            else
                slotsByGun.computeIfAbsent(gunType, ignored -> new ArrayList<>()).add(data.getAmmoInventoryStart() + slot);
        }

        slotsByGun.forEach((gunType, slots) ->
        {
            ShootableType ammoType = gunAmmo(type, gunType, requested);
            if (ammoType == null)
            {
                banks.add(problem(gunType.getName(), slots.size(), requested == null ? "no default ammunition" : requested.getName() + " does not fit this gun"));
                return;
            }
            banks.add(fill(data, gunType.getName(), slots, ammoType, replace, displaced));
        });

        if (!unmounted.isEmpty())
            banks.add(problem("gun ammunition", unmounted.size(), "no gun mounted"));
    }

    /**
     * The gun decides what it accepts, exactly as it does in a player's hands, so a
     * mounted launcher takes the same rounds either way. Without a requested round the
     * gun's default is used when it comes from the driveable's own content pack; otherwise
     * the gun's first round from that pack, and only failing that the default.
     */
    @Nullable
    private static ShootableType gunAmmo(DriveableType type, GunType gunType, @Nullable ShootableType requested)
    {
        if (requested != null)
            return gunType.getAmmoTypes().contains(requested) ? requested : null;
        ShootableType fallback = gunType.getDefaultAmmo().orElse(null);
        if (fallback == null || samePack(type, fallback))
            return fallback;
        return gunType.getAmmoTypes().stream().filter(ammo -> samePack(type, ammo)).findFirst().orElse(fallback);
    }

    private static boolean samePack(DriveableType type, ShootableType ammo)
    {
        return Objects.equals(ammo.getContentPack(), type.getContentPack());
    }

    private static void loadWeaponBank(DriveableType type, DriveableData data, @Nullable ShootableType requested, boolean replace, List<BankReport> banks, List<ItemStack> displaced, boolean bombBank)
    {
        int size = bombBank ? data.getNumBombSlots() : data.getNumMissileSlots();
        if (size <= 0)
            return;

        List<EnumWeaponType> candidates = bankWeaponTypes(type.weaponType(false), type.weaponType(true), bombBank);
        String label = bankLabel(candidates.get(0));
        ShootableType ammoType = requested == null ? resolveBankAmmo(type, candidates) : acceptRequestedBankAmmo(type, candidates, requested);
        List<Integer> slots = new ArrayList<>(size);
        int start = bombBank ? data.getBombInventoryStart() : data.getMissileInventoryStart();
        for (int index = 0; index < size; index++)
            slots.add(start + index);

        if (ammoType == null)
        {
            banks.add(problem(label, size, requested == null ? "no " + label + " ammunition available" : requested.getName() + " is not " + label + " ammunition this driveable accepts"));
            return;
        }
        List<ShootableType> mix = requested == null ? declaredMix(type, ammoType) : List.of(ammoType);
        if (mix.size() <= 1 || slots.size() < 2)
        {
            banks.add(fill(data, label, slots, mix.get(0), replace, displaced));
            return;
        }
        // A bank with several declared rounds of its kind gets a spread of them, so the crew can switch rounds
        // straight away; the slots are dealt out in definition order, the default round first.
        int kinds = Math.min(mix.size(), slots.size());
        for (int kind = 0; kind < kinds; kind++)
        {
            List<Integer> share = new ArrayList<>();
            for (int index = kind; index < slots.size(); index += kinds)
                share.add(slots.get(index));
            banks.add(fill(data, label, share, mix.get(kind), replace, displaced));
        }
    }

    /**
     * The driveable's declared rounds for the weapons that share the bank of the default round, that one first: those of its
     * own weapon type, and those of the other weapon where the driveable fires shells with one and missiles with the other.
     */
    private static List<ShootableType> declaredMix(DriveableType type, ShootableType defaultRound)
    {
        if (!(defaultRound instanceof BulletType defaultBullet))
            return List.of(defaultRound);
        Set<ShootableType> mix = new LinkedHashSet<>();
        mix.add(defaultRound);
        List<EnumWeaponType> bank = BOMB_BANK.contains(defaultBullet.getWeaponType()) ? BOMB_BANK : MISSILE_BANK;
        Set<EnumWeaponType> fed = EnumSet.of(defaultBullet.getWeaponType());
        Stream.of(type.weaponType(false), type.weaponType(true)).filter(bank::contains).forEach(fed::add);
        for (BulletType declared : type.getAmmoTypes())
        {
            if (fed.contains(declared.getWeaponType()))
                mix.add(declared);
        }
        // Rounds from the driveable's own content pack only, unless it declares none of this kind.
        return ownPackFirst(type, mix);
    }

    /**
     * Weapon types this bank may be loaded with, best first.
     *
     * <p>
     * A definition normally states what it fires, so its own declaration wins. The
     * rest of the bank's types follow it, because legacy definitions can declare the
     * slots and leave the weapon type to be inferred from a position key that a later
     * key then overwrote.
     * </p>
     */
    static List<EnumWeaponType> bankWeaponTypes(EnumWeaponType primary, EnumWeaponType secondary, boolean bombBank)
    {
        List<EnumWeaponType> canonical = bombBank ? BOMB_BANK : MISSILE_BANK;
        List<EnumWeaponType> ordered = new ArrayList<>(canonical.size());
        for (EnumWeaponType declared : List.of(primary, secondary))
        {
            if (canonical.contains(declared) && !ordered.contains(declared))
                ordered.add(declared);
        }
        canonical.stream().filter(weapon -> !ordered.contains(weapon)).forEach(ordered::add);
        return ordered;
    }

    /**
     * The driveable's own {@code Ammo} list decides, its first matching entry winning the
     * way the first entry of a gun's list is that gun's default round.
     *
     * <p>
     * Official content routinely declares bomb or shell slots and no ammunition at all,
     * relying on {@code AcceptAllAmmo} to take whatever is loaded by hand. Such a definition
     * falls back to the least destructive registered round of the right kind, preferring the
     * driveable's own content pack, so an aircraft is rearmed with the small bomb of its own
     * pack rather than with the largest one some other pack happens to register.
     * </p>
     */
    @Nullable
    private static ShootableType resolveBankAmmo(DriveableType type, List<EnumWeaponType> candidates)
    {
        for (EnumWeaponType weapon : candidates)
        {
            for (BulletType declared : type.getAmmoTypes())
            {
                if (declared.getWeaponType() == weapon)
                    return declared;
            }
        }
        if (!type.isAcceptAllAmmo())
            return null;
        for (EnumWeaponType weapon : candidates)
        {
            ShootableType fallback = weakestRegisteredAmmo(type, weapon);
            if (fallback != null)
                return fallback;
        }
        return null;
    }

    @Nullable
    private static ShootableType acceptRequestedBankAmmo(DriveableType type, List<EnumWeaponType> candidates, ShootableType requested)
    {
        return requested instanceof BulletType bulletType && candidates.contains(bulletType.getWeaponType()) && type.isValidAmmo(bulletType) ? requested : null;
    }

    @Nullable
    private static ShootableType weakestRegisteredAmmo(DriveableType type, EnumWeaponType weapon)
    {
        ShootableType best = null;
        boolean bestInPack = false;
        for (ShootableType candidate : ShootableType.registeredAmmoTypes())
        {
            if (!(candidate instanceof BulletType bulletType) || bulletType.getWeaponType() != weapon || !type.isValidAmmo(bulletType))
                continue;
            boolean inPack = Objects.equals(candidate.getContentPack(), type.getContentPack());
            if (best == null || inPack && !bestInPack || inPack == bestInPack && candidate.getExplosionRadius() < best.getExplosionRadius())
            {
                best = candidate;
                bestInPack = inPack;
            }
        }
        return best;
    }

    /**
     * A mecha fires the guns held in its tool slots and reloads them from its own
     * inventory, so its ammunition belongs in the cargo slots rather than in a weapon
     * bank. One stack per hand gun is enough for the mecha to keep reloading itself.
     */
    private static void loadMechaHandGunSupply(DriveableType type, DriveableData data, @Nullable ShootableType requested, List<BankReport> banks)
    {
        if (!(type instanceof MechaType) || data.getNumCargoSlots() <= 0)
            return;

        for (EnumMechaSlotType handSlot : List.of(EnumMechaSlotType.LEFT_TOOL, EnumMechaSlotType.RIGHT_TOOL))
        {
            ItemStack held = data.getMechaAddon(handSlot);
            if (!(held.getItem() instanceof GunItem gunItem))
                continue;
            String label = handSlot.name().toLowerCase(Locale.ROOT).replace('_', ' ') + " " + gunItem.getConfigType().getName();
            ShootableType ammoType = gunAmmo(type, gunItem.getConfigType(), requested);
            if (ammoType == null)
            {
                banks.add(problem(label, 1, requested == null ? "no default ammunition" : requested.getName() + " does not fit this gun"));
                continue;
            }
            banks.add(supplyCargo(data, label, ammoType));
        }
    }

    private static BankReport supplyCargo(DriveableData data, String label, ShootableType ammoType)
    {
        int start = data.getCargoInventoryStart();
        int freeSlot = -1;
        for (int index = 0; index < data.getNumCargoSlots(); index++)
        {
            ItemStack stack = data.getItem(start + index);
            if (stack.getItem() instanceof ShootableItem item && item.getConfigType() == ammoType)
                return new BankReport(label, 1, ammoType.getName(), 0, 0, 0, 1, null);
            if (stack.isEmpty() && freeSlot < 0)
                freeSlot = start + index;
        }
        if (freeSlot < 0)
            return problem(label, 1, "no free cargo slot for " + ammoType.getName());

        ItemStack supply = createAmmoStack(ammoType);
        if (supply.isEmpty())
            return problem(label, 1, "ammunition item is not registered: " + ammoType.getShortName());
        supply.setCount(supply.getMaxStackSize());
        data.setItem(freeSlot, supply);
        return new BankReport(label, 1, ammoType.getName(), 1, 0, 0, 0, null);
    }

    private static BankReport fill(DriveableData data, String label, List<Integer> slots, ShootableType ammoType, boolean replaceMismatched, List<ItemStack> displaced)
    {
        ItemStack template = createAmmoStack(ammoType);
        if (template.isEmpty())
            return problem(label, slots.size(), "ammunition item is not registered: " + ammoType.getShortName());

        int loaded = 0;
        int toppedUp = 0;
        int replaced = 0;
        int kept = 0;
        for (int slot : slots)
        {
            ItemStack current = data.getItem(slot);
            boolean sameType = current.getItem() instanceof ShootableItem item && item.getConfigType() == ammoType;
            if (sameType)
            {
                if (isFull(current, data.getMaxStackSize()))
                {
                    ++kept;
                    continue;
                }
                ItemStack toppedUpStack = current.copy();
                topUp(toppedUpStack, ammoType);
                toppedUpStack.setCount(Math.min(toppedUpStack.getMaxStackSize(), data.getMaxStackSize()));
                data.setItem(slot, toppedUpStack);
                ++toppedUp;
                continue;
            }
            if (!current.isEmpty() && !replaceMismatched)
            {
                ++kept;
                continue;
            }

            if (current.isEmpty())
                ++loaded;
            else
            {
                displaced.add(current.copy());
                ++replaced;
            }
            data.setItem(slot, template.copyWithCount(Math.min(template.getMaxStackSize(), data.getMaxStackSize())));
        }
        return new BankReport(label, slots.size(), ammoType.getName(), loaded, toppedUp, replaced, kept, null);
    }

    /** A full item of a gun's default round on this driveable, or nothing for a gun without one. */
    static ItemStack defaultGunStack(DriveableType type, GunType gunType)
    {
        ShootableType round = gunAmmo(type, gunType, null);
        return round == null ? ItemStack.EMPTY : createAmmoStack(round);
    }

    /** A full item of the default round of exactly the selected driver bank, or nothing for a bank without one. */
    static ItemStack defaultBankStack(DriveableType type, boolean secondary)
    {
        return defaultBankAmmo(type, secondary).map(DriveableAmmoLoader::createAmmoStack).orElse(ItemStack.EMPTY);
    }

    /** Creates a full ammunition item; the destination supplies its stack limit. */
    private static ItemStack createAmmoStack(ShootableType ammoType)
    {
        ItemStack stack = ModUtils.getItemStack(ammoType, 1).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty() && ammoType.getRoundsPerItem() > 1)
            ShootableItem.setRoundsRemaining(stack, ammoType.getRoundsPerItem());
        return stack;
    }

    private static void topUp(ItemStack stack, ShootableType ammoType)
    {
        if (ammoType.getRoundsPerItem() > 1)
            ShootableItem.setRoundsRemaining(stack, ammoType.getRoundsPerItem());
        else
            stack.setCount(1);
    }

    private static boolean isFull(ItemStack stack, int inventoryLimit)
    {
        return stack.getCount() >= Math.min(stack.getMaxStackSize(), inventoryLimit) && ShootableItem.getRoundsRemaining(stack) >= Math.max(1, ShootableItem.getMaxRounds(stack));
    }

    private static BankReport problem(String label, int slots, String problem)
    {
        return new BankReport(label, slots, null, 0, 0, 0, 0, problem);
    }

    private static String bankLabel(EnumWeaponType weapon)
    {
        return switch (weapon)
        {
            case BOMB -> "bombs";
            case MINE -> "mines";
            case MISSILE -> "missiles";
            case SHELL -> "shells";
            default -> weapon.name().toLowerCase(Locale.ROOT);
        };
    }
}
