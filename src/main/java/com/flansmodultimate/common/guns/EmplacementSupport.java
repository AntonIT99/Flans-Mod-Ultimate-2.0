package com.flansmodultimate.common.guns;

import com.flansmodultimate.api.driveables.IEmplacement;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.item.GunItem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.function.Predicate;

/** Validated non-player deployment, without calling player item interactions. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EmplacementSupport
{
    public static Optional<IEmplacement> deploy(LivingEntity operator, ItemStack weapon, BlockPos support, Direction facing, Predicate<IEmplacement> condition)
    {
        Level level = operator.level();
        BlockPos position = support.above();
        if (level.isClientSide || !operator.isAlive() || weapon.isEmpty() || !(weapon.getItem() instanceof GunItem gun) || !gun.getConfigType().isDeployable()
            || operator.distanceToSqr(position.getCenter()) > 16D || !level.getWorldBorder().isWithinBounds(position))
            return Optional.empty();
        DeployedGunPlacement placement = DeployedGunPlacement.find(level, support, facing).orElse(null);
        if (placement == null)
            return Optional.empty();
        DeployedGun placed = placement.createGun(level, gun.getConfigType());
        if (placed.getEmplacementOperatorPosition(operator).isEmpty() || !level.noCollision(placed, placement.gunBox()) || !condition.test(placed) || !level.addFreshEntity(placed))
            return Optional.empty();
        weapon.shrink(1);
        return Optional.of(placed);
    }
}
