package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.VehicleArmorSpecReader;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.driveables.physics.RealWorldSpecReader;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * Something mounted on a vehicle, such as armour skirts or stowage. It goes to one named point of the vehicle and brings a model
 * of its own, whose parts are drawn as parts of the vehicle, in the skin of the vehicle. One with {@code SetupPart} lines also adds hitboxes with health and armour that the vehicle does not have without
 * it; one without them only changes the look. Weapons it brings are {@code AttachmentShootPoint} lines of the vehicle, which knows where they sit.
 */
@NoArgsConstructor
public class VehicleAttachmentType extends InfoType
{
    /** What a part costs a round that pierces it, unless its line says otherwise: its armour is what counts. */
    private static final float DEFAULT_PENETRATION_RESISTANCE = 0F;

    /** The point of the vehicle it goes to, in lower case. */
    @Getter
    protected String point = StringUtils.EMPTY;
    /** What all its pieces weigh together, in kilograms, or null when its definition does not tell. The vehicle carries that weight, and the boxes get their health from it. */
    @Getter
    @Nullable
    protected Float massKg;
    /** What its drag takes from the top speed of an aircraft, in km/h. */
    @Getter
    protected float speedLossKmh;
    /** The fuel it holds on top of the tank of the vehicle, in the unit of {@code FuelTankSize}. */
    @Getter
    protected int fuelTankSize;
    /** The boxes it adds, with health in the unit of the vehicle's own {@code SetupPart} lines, which only tells their shares when the mass is known. */
    @Getter
    protected Map<EnumDriveablePart, CollisionBox> parts = Map.of();
    /** Armour of those boxes. */
    @Getter
    protected Map<EnumDriveablePart, ArmorPlate> plates = Map.of();
    /** Names of the models made for one vehicle each, by its short name in lower case. */
    protected Map<String, String> vehicleModelNames = Map.of();
    /** The classes of those models. Client only. */
    private Map<String, String> vehicleModelClassNames = Map.of();

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        point = ArmorPatch.name(readValue("Point", point, file));
        if (point.isEmpty())
            logError("A vehicle attachment needs the Point of the vehicle it goes to", file);
        Map<String, String> vehicleModels = new HashMap<>();
        for (String[] values : readValuesInLines("ModelOnVehicle", file, 2).orElse(List.of()))
            vehicleModels.put(vehicleKey(values[0]), values[1]);
        vehicleModelNames = Map.copyOf(vehicleModels);
        if (vehicleModelNames.isEmpty() && StringUtils.isBlank(modelName))
            logError("A vehicle attachment needs a Model or a ModelOnVehicle to be seen", file);
        RealWorldSpecReader.Result spec = RealWorldSpecReader.read(file);
        spec.warnings().forEach(warning -> logError(warning, file));
        massKg = spec.spec().massKg();
        speedLossKmh = Math.max(0F, readValue("RealSpeedLossKmh", speedLossKmh, file));
        fuelTankSize = Math.max(0, readValue("FuelTankSize", fuelTankSize, file));
        readParts(file);
    }

    private void readParts(TypeFile file)
    {
        Map<EnumDriveablePart, CollisionBox> boxes = new EnumMap<>(EnumDriveablePart.class);
        for (String[] values : readValuesInLines("SetupPart", file, 8).orElse(List.of()))
        {
            EnumDriveablePart part = EnumDriveablePart.getPart(values[0]);
            try
            {
                if (part == null)
                    logError("Unknown driveable part in SetupPart: " + values[0], file);
                else
                    boxes.put(part, DriveableType.readPartBox(values, 0, values.length > 8 ? Float.parseFloat(values[8]) : DEFAULT_PENETRATION_RESISTANCE, 0F));
            }
            catch (NumberFormatException e)
            {
                logError("SetupPart expects part health x y z width height depth [resistance]", file);
            }
        }
        parts = Collections.unmodifiableMap(boxes);
        VehicleArmorSpecReader.Result armor = VehicleArmorSpecReader.read(file);
        armor.warnings().forEach(warning -> logError(warning, file));
        plates = armor.spec().partOverrides();
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        Map<String, String> classNames = new HashMap<>();
        vehicleModelNames.forEach((vehicle, name) -> classNames.put(vehicle, findModelClass(name, contentPack)));
        vehicleModelClassNames = Map.copyOf(classNames);
    }

    private static String vehicleKey(String shortName)
    {
        return shortName.toLowerCase(Locale.ROOT);
    }

    /** @return whether its model was made for the vehicle, or for every vehicle that has its point */
    public boolean fits(DriveableType vehicle)
    {
        return StringUtils.isNotBlank(modelName) || vehicleModelNames.containsKey(vehicleKey(vehicle.getOriginalShortName()));
    }

    /** @return the class of its model on a vehicle, which may be blank. Client only. */
    public String getModelClassName(DriveableType vehicle)
    {
        String own = vehicleModelClassNames.get(vehicleKey(vehicle.getOriginalShortName()));
        return own == null ? getModelClassName() : own;
    }

    /** @return the short names of the vehicles it has a model of their own for */
    public Collection<String> getVehiclesWithOwnModel()
    {
        return vehicleModelNames.keySet();
    }
}
