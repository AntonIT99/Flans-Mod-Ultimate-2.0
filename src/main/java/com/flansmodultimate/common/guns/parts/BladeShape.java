package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.TypeFile;
import org.apache.commons.lang3.StringUtils;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/** The shapes of energy blade that a part can make. */
public enum BladeShape
{
    ROUND,
    /** Wide and thin, with a slanted tip */
    FLAT;

    static BladeShape read(TypeFile file)
    {
        String name = readValue("BladeShape", StringUtils.EMPTY, file);
        for (BladeShape shape : values())
            if (shape.name().equalsIgnoreCase(name))
                return shape;
        if (StringUtils.isNotBlank(name))
            logError("Unknown BladeShape '" + name + "'; using Round", file);
        return ROUND;
    }
}
