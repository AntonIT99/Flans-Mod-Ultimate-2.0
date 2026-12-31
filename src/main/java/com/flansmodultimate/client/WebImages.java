package com.flansmodultimate.client;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.teams.TeamFlagUrl;
import com.mojang.blaze3d.platform.NativeImage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Predicate;

/** Downloads the PNG images that a server or another player names by a web address, with limits on what they can make a client fetch. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WebImages
{
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 4;
    private static final int OK = 200;
    private static final int FIRST_REDIRECT = 300;
    private static final int LAST_REDIRECT = 399;
    private static final String SECURE = "https";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;
    /** Where the header of a PNG has its width, followed by its height. */
    private static final int WIDTH_OFFSET = 16;
    private static final int HEADER_LENGTH = 24;
    // Every step is checked, so redirects are followed here.
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();

    /** The size of an image in pixels. */
    public record Size(int width, int height)
    {}

    /**
     * Downloads an image in the background. The one who gets it has to close it.
     *
     * @param maxSize
     *            how many pixels wide and high it can be
     * @param allowed
     *            tells the addresses that may be asked, also those the first one leads to
     */
    public static CompletableFuture<NativeImage> download(URI address, int maxSize, Predicate<URI> allowed)
    {
        return CompletableFuture.supplyAsync(() ->
        {
            try
            {
                return read(fetch(address, allowed), maxSize);
            }
            catch (IOException exception)
            {
                throw new CompletionException(exception);
            }
            catch (InterruptedException exception)
            {
                Thread.currentThread().interrupt();
                throw new CompletionException(exception);
            }
        }, Util.backgroundExecutor());
    }

    /** What a failed download is logged with. */
    public static String reason(Throwable failure)
    {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
        return String.valueOf(cause.getMessage());
    }

    private static byte[] fetch(URI address, Predicate<URI> allowed) throws IOException, InterruptedException
    {
        URI next = address;
        for (int step = 0; step <= MAX_REDIRECTS; step++)
        {
            if (!allowed.test(next))
                throw new IOException("the site " + next.getHost() + " is not allowed");
            HttpRequest request = HttpRequest.newBuilder(next).timeout(TIMEOUT).header("Accept", "image/png").header("User-Agent", FlansMod.MOD_ID).GET().build();
            HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body())
            {
                int status = response.statusCode();
                if (status == OK)
                    return readAll(body);
                String target = response.headers().firstValue("Location").orElse(null);
                if (status < FIRST_REDIRECT || status > LAST_REDIRECT || target == null)
                    throw new IOException("the server answered HTTP " + status);
                next = redirect(next, target);
            }
        }
        throw new IOException("the address leads to more than " + MAX_REDIRECTS + " others");
    }

    /** The address one leads to, which must not be a less safe one. */
    static URI redirect(URI from, String target) throws IOException
    {
        URI to;
        try
        {
            to = TeamFlagUrl.parse(from.resolve(target).toString());
        }
        catch (IllegalArgumentException exception)
        {
            to = null;
        }
        if (to == null || SECURE.equalsIgnoreCase(from.getScheme()) && !SECURE.equalsIgnoreCase(to.getScheme()))
            throw new IOException("the address leads to one that cannot be used");
        return to;
    }

    private static byte[] readAll(InputStream body) throws IOException
    {
        byte[] bytes = body.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES)
            throw new IOException("the image is larger than " + MAX_BYTES / 1024 / 1024 + " MiB");
        return bytes;
    }

    /** Reads a PNG whose size is known to be within the limit before any of its pixels is unpacked. */
    private static NativeImage read(byte[] bytes, int maxSize) throws IOException
    {
        Size size = size(bytes);
        if (size == null)
            throw new IOException("it is not a PNG image");
        if (size.width > maxSize || size.height > maxSize)
            throw new IOException("the image is " + size.width + "x" + size.height + " pixels, more than " + maxSize + " a side");
        return NativeImage.read(new ByteArrayInputStream(bytes));
    }

    /** The size a PNG says it has, from its first bytes, or null when it is none. */
    @Nullable
    public static Size size(byte[] bytes)
    {
        if (bytes.length < HEADER_LENGTH)
            return null;
        ByteBuffer header = ByteBuffer.wrap(bytes);
        int width = header.getInt(WIDTH_OFFSET);
        int height = header.getInt(WIDTH_OFFSET + Integer.BYTES);
        return header.getLong(0) == PNG_SIGNATURE && width > 0 && height > 0 ? new Size(width, height) : null;
    }

    /** The size of the PNG a stream begins with, or null when it is none. */
    @Nullable
    public static Size size(InputStream stream) throws IOException
    {
        return size(stream.readNBytes(HEADER_LENGTH));
    }
}
