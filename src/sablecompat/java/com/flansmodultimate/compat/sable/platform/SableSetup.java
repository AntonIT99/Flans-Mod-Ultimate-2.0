package com.flansmodultimate.compat.sable.platform;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.driveables.physics.VehicleDeckContact;
import com.flansmodultimate.compat.sable.SableVehicleContact;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.compat.sable.SableEmplacementFrame;
import com.flansmodultimate.common.explosions.ExplosionCrater;
import com.flansmodultimate.compat.sable.SableBlast;
import com.flansmodultimate.common.raytracing.MovingBlockImpulse;
import com.flansmodultimate.common.raytracing.Raytracer;
import com.flansmodultimate.compat.sable.SableGunfire;
import com.flansmodultimate.compat.sable.SableShotClipper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;

@EventBusSubscriber(modid = FlansMod.MOD_ID)
public final class SableSetup
{
    private SableSetup()
    {
    }

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event)
    {
        if (ModList.get().isLoaded("sable"))
            ModList.get().getModContainerById(FlansMod.MOD_ID).ifPresent(SableConfig::register);
    }

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event)
    {
        if (ModList.get().isLoaded("sable"))
            event.enqueueWork(() ->
            {
                VehicleDeckContact.setReleaseMotion(SableVehicleContact::release);
                VehicleDeckContact.setHullClipper(SableVehicleContact::clip);
                VehicleDeckContact.setResolver(SableVehicleContact::apply);
                VehicleDeckContact.setLoad(SableVehicleContact::load);
                VehicleDeckContact.setStrikeReaction(SableVehicleContact::strike);
                VehicleDeckContact.setTouchdown(SableVehicleContact::touchdown);
                VehicleDeckContact.setBrace(SableVehicleContact::brace);
                Raytracer.setMovingBlockClipper(SableShotClipper::nearest);
                ExplosionCrater.setStructureLookup(SableBlast::near);
                MovingBlockImpulse.setImpact(SableGunfire::impact);
                MovingBlockImpulse.setRecoil(SableGunfire::recoil);
                EmplacementFrame.Lookup.setReleaseVelocity(SableEmplacementFrame::releaseVelocity);
                EmplacementFrame.Lookup.setResolver(SableEmplacementFrame::at);
            });
    }
}
