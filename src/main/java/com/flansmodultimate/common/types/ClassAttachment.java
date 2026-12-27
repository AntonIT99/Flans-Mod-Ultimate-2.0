package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * An armour attachment a whole class wears, from a line such as {@code ArmourAttachment WaffenfarbeArtillery For=Feldgrau}. It
 * goes on every piece of the uniform it fits, so a class names it once.
 *
 * @param attachment
 *            the short name of the attachment
 * @param uniforms
 *            the variants and sets it belongs to; empty for all of them
 * @param provider
 *            the content pack that defines the class, which resolves the attachment
 */
public record ClassAttachment(String attachment, List<String> uniforms, @Nullable IContentProvider provider)
{
    private static final String KEY = "ArmourAttachment";
    private static final String KEY_FOR = "For";

    static List<ClassAttachment> read(TypeFile file)
    {
        List<ClassAttachment> attachments = new ArrayList<>();
        for (String[] values : readValuesInLines(KEY, file, 1).orElse(List.of()))
        {
            List<String> uniforms = List.of();
            for (int i = 1; i < values.length; i++)
            {
                if (KEY_FOR.equalsIgnoreCase(StringUtils.substringBefore(values[i], "=")))
                    uniforms = List.of(StringUtils.split(StringUtils.substringAfter(values[i], "="), ','));
                else
                    FlansLog.log.warn("Unknown entry '{}' of an {} in {}", values[i], KEY, file.getName());
            }
            attachments.add(new ClassAttachment(values[0], uniforms, file.getContentPack()));
        }
        return List.copyOf(attachments);
    }

    /** @param variant the variant worn, or null for a class without variants */
    boolean fits(@Nullable ArmourVariant variant)
    {
        return ArmourOption.fits(uniforms, variant);
    }

    /** @return what it names, or null for something that is not an armour attachment */
    @Nullable
    ArmorAttachmentType resolve()
    {
        return InfoType.getInfoType(attachment, provider) instanceof ArmorAttachmentType type ? type : null;
    }
}
