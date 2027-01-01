package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.content.IContentProvider;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class DriveableAmmoLoaderTest
{
    @Test
    void defaultOrdnanceStaysInTheSelectedWeaponBank()
    {
        DriveableType type = mock(DriveableType.class);
        BulletType shell = mock(BulletType.class);
        BulletType bomb = mock(BulletType.class);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.BOMB);
        when(shell.getWeaponType()).thenReturn(EnumWeaponType.SHELL);
        when(bomb.getWeaponType()).thenReturn(EnumWeaponType.BOMB);
        when(type.getAmmoTypes()).thenReturn(List.of(bomb, shell));
        assertSame(shell, DriveableAmmoLoader.defaultBankAmmo(type, false).orElseThrow());
        assertSame(bomb, DriveableAmmoLoader.defaultBankAmmo(type, true).orElseThrow());
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        assertFalse(DriveableAmmoLoader.defaultBankAmmo(type, true).isPresent());
    }

    @Test
    void everyDeclaredRoundOfTheBankIsOfferedWithTheDefaultOneFirst()
    {
        DriveableType type = mock(DriveableType.class);
        BulletType piercing = mock(BulletType.class);
        BulletType explosive = mock(BulletType.class);
        BulletType bomb = mock(BulletType.class);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.BOMB);
        when(piercing.getWeaponType()).thenReturn(EnumWeaponType.SHELL);
        when(explosive.getWeaponType()).thenReturn(EnumWeaponType.SHELL);
        when(bomb.getWeaponType()).thenReturn(EnumWeaponType.BOMB);
        when(type.getAmmoTypes()).thenReturn(List.of(bomb, piercing, explosive));
        assertEquals(List.of(piercing, explosive), DriveableAmmoLoader.defaultBankAmmoChoices(type, false));
        assertEquals(List.of(bomb), DriveableAmmoLoader.defaultBankAmmoChoices(type, true));
        // The first of the choices stays the one round the operator commands and the rearming code load.
        assertSame(piercing, DriveableAmmoLoader.defaultBankAmmo(type, false).orElseThrow());
        when(type.weaponType(false)).thenReturn(EnumWeaponType.NONE);
        assertEquals(List.of(), DriveableAmmoLoader.defaultBankAmmoChoices(type, false));
    }

    @Test
    void prefersTheWeaponTypeTheDefinitionDeclaresForEachBank()
    {
        assertEquals(List.of(EnumWeaponType.MINE, EnumWeaponType.BOMB), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.MINE, EnumWeaponType.GUN, true));
        assertEquals(List.of(EnumWeaponType.SHELL, EnumWeaponType.MISSILE), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.SHELL, EnumWeaponType.GUN, false));
        assertEquals(List.of(EnumWeaponType.MISSILE, EnumWeaponType.SHELL), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.BOMB, EnumWeaponType.MISSILE, false));
    }

    @Test
    void keepsBothBankTypesWhenOneDefinitionDeclaresBoth()
    {
        assertEquals(List.of(EnumWeaponType.SHELL, EnumWeaponType.MISSILE), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.SHELL, EnumWeaponType.MISSILE, false));
        assertEquals(List.of(EnumWeaponType.MINE, EnumWeaponType.BOMB), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.MINE, EnumWeaponType.BOMB, true));
    }

    @Test
    void fallsBackToTheCanonicalOrderWhenNoBankIsDeclared()
    {
        assertEquals(List.of(EnumWeaponType.BOMB, EnumWeaponType.MINE), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.NONE, EnumWeaponType.GUN, true));
        assertEquals(List.of(EnumWeaponType.MISSILE, EnumWeaponType.SHELL), DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.NONE, EnumWeaponType.NONE, false));
    }

    @Test
    void neverOffersTheOtherBanksWeaponTypes()
    {
        assertFalse(DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.BOMB, EnumWeaponType.SHELL, true).contains(EnumWeaponType.SHELL));
        assertFalse(DriveableAmmoLoader.bankWeaponTypes(EnumWeaponType.BOMB, EnumWeaponType.SHELL, false).contains(EnumWeaponType.BOMB));
    }

    @Test
    void shellsAndMissilesShareTheirSlotsWhenTheDriveableFiresBoth()
    {
        DriveableType type = mock(DriveableType.class);
        DriveableData data = mock(DriveableData.class);
        BulletType shell = round(type, EnumWeaponType.SHELL);
        BulletType missile = round(type, EnumWeaponType.MISSILE);
        when(data.getNumMissileSlots()).thenReturn(6);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.MISSILE);
        when(type.getAmmoTypes()).thenReturn(List.of(missile, shell));
        assertEquals(List.of(shell, missile), List.copyOf(DriveableAmmoLoader.defaultAmmo(type, data)));
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        assertEquals(List.of(shell), List.copyOf(DriveableAmmoLoader.defaultAmmo(type, data)));
    }

    @Test
    void onlyRoundsTheWeaponsFireCanBePicked()
    {
        DriveableType type = mock(DriveableType.class);
        BulletType shell = round(type, EnumWeaponType.SHELL);
        BulletType missile = round(type, EnumWeaponType.MISSILE);
        BulletType bomb = round(type, EnumWeaponType.BOMB);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.GUN);
        when(type.getAmmoTypes()).thenReturn(List.of(bomb, missile, shell));
        assertEquals(List.of(shell), DriveableAmmoLoader.bankChoices(type, false));
        // Bomb slots without a declared bomb weapon keep offering every round of their kind.
        assertEquals(List.of(bomb), DriveableAmmoLoader.bankChoices(type, true));
    }

    @Test
    void acceptAllDriveablesOfferDeclaredRoundsThenThoseOfTheirOwnPack()
    {
        DriveableType type = mock(DriveableType.class);
        IContentProvider ownPack = mock(IContentProvider.class);
        BulletType declared = round(type, EnumWeaponType.BOMB);
        BulletType foreign = round(type, EnumWeaponType.BOMB);
        BulletType own = round(type, EnumWeaponType.BOMB);
        when(type.getContentPack()).thenReturn(ownPack);
        when(own.getContentPack()).thenReturn(ownPack);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.BOMB);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        when(type.isAcceptAllAmmo()).thenReturn(true);
        when(type.getAmmoTypes()).thenReturn(List.of(declared));
        try (var registry = mockStatic(ShootableType.class))
        {
            registry.when(ShootableType::registeredAmmoTypes).thenReturn(List.of(foreign, declared, own));
            assertEquals(List.of(declared, own, foreign), DriveableAmmoLoader.bankChoices(type, true));
        }
    }

    @Test
    void pickedRoundTheDriveableDoesNotTakeIsIgnored()
    {
        DriveableType type = mock(DriveableType.class);
        DriveableData data = mock(DriveableData.class);
        BulletType shell = round(type, EnumWeaponType.SHELL);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.BOMB);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        assertEquals(List.of(), DriveableAmmoLoader.bankSlotsFor(type, data, true, 0, 1, shell));
        verifyNoInteractions(data);
    }

    @Test
    void weaponSlotsOnlyTakeWhatTheirWeaponFires()
    {
        DriveableType type = mock(DriveableType.class);
        DriveableData data = mock(DriveableData.class);
        // Two gun slots, of which only the first has a gun, then a bomb slot and a shell slot.
        when(data.getBombInventoryStart()).thenReturn(2);
        when(data.getMissileInventoryStart()).thenReturn(3);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.BOMB);
        BulletType belt = round(type, EnumWeaponType.NONE);
        BulletType bomb = round(type, EnumWeaponType.BOMB);
        BulletType shell = round(type, EnumWeaponType.SHELL);
        when(type.getGunTypeForAmmoSlot(0)).thenReturn(mock(GunType.class));
        when(type.isValidGunAmmo(0, belt)).thenReturn(true);
        assertEquals(List.of(true, false, false), slotsTaking(type, data, belt));
        assertEquals(List.of(false, true, false), slotsTaking(type, data, bomb));
        assertEquals(List.of(false, false, true), slotsTaking(type, data, shell));
        // An item that is no ammunition only gets past a gun slot without a gun, unless the driveable filters its ammunition.
        assertEquals(List.of(false, false, false), slotsTaking(type, data, null));
        assertTrue(DriveableAmmoLoader.acceptsInSlot(type, data, 1, (ShootableType) null));
        when(type.isFilterAmmunition()).thenReturn(true);
        assertFalse(DriveableAmmoLoader.acceptsInSlot(type, data, 1, (ShootableType) null));
        assertTrue(DriveableAmmoLoader.acceptsInSlot(type, data, 1, shell));
    }

    private static List<Boolean> slotsTaking(DriveableType type, DriveableData data, @Nullable ShootableType round)
    {
        return Stream.of(0, 2, 3).map(slot -> DriveableAmmoLoader.acceptsInSlot(type, data, slot, round)).toList();
    }

    private static BulletType round(DriveableType type, EnumWeaponType weapon)
    {
        BulletType round = mock(BulletType.class);
        when(round.getWeaponType()).thenReturn(weapon);
        when(type.isValidAmmo(round)).thenReturn(true);
        return round;
    }
}
