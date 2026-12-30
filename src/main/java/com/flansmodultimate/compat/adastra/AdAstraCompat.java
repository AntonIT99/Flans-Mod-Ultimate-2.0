package com.flansmodultimate.compat.adastra;

import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Entry point of the optional support for Ad Astra, whose classes only {@link AdAstraLink} touches. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AdAstraCompat
{
    public static final String MOD_ID = "ad_astra";

    /** Looks for Ad Astra once, during common setup. */
    public static void init()
    {
        if (!PlatformEnvironment.isModLoaded(MOD_ID))
            return;
        try
        {
            AdAstraLink.register();
        }
        catch (LinkageError | RuntimeException exception)
        {
            FlansLog.log.warn("Could not hook into Ad Astra; its planets treat vehicles as they treat everything else", exception);
        }
    }
}
