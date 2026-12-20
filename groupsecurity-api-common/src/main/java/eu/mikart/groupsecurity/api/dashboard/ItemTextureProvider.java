package eu.mikart.groupsecurity.api.dashboard;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * Resolves an item or custom model texture for dashboard UI widgets such as
 * inventory viewers and item grids.
 */
@FunctionalInterface
public interface ItemTextureProvider {
    /**
     * Resolves a texture for a namespaced key (e.g. {@code minecraft:diamond_sword} or {@code mikart:ruby_blade}).
     *
     * @param namespace validated lowercase namespace
     * @param key validated lowercase resource key
     * @return resolved texture bytes or external URL, or empty to fall through to other providers
     */
    Optional<Texture> resolve(String namespace, String key);

    /**
     * Resolved texture payload: either raw image bytes or an HTTPS/HTTP redirect URL.
     *
     * @param bytes raw image bytes, or null when {@code redirectUrl} is used
     * @param contentType MIME type (e.g. {@code image/png}), or null when {@code redirectUrl} is used
     * @param redirectUrl external image URL, or null when {@code bytes} are provided
     */
    record Texture(byte @Nullable [] bytes, @Nullable String contentType, @Nullable String redirectUrl) {
        /** Validates the texture and copies any supplied image bytes. */
        public Texture {
            if ((bytes == null || bytes.length == 0) && (redirectUrl == null || redirectUrl.isBlank())) {
                throw new IllegalArgumentException("Texture must provide either image bytes or a redirect URL");
            }
            if (bytes != null) {
                bytes = bytes.clone();
                Objects.requireNonNull(contentType, "contentType");
            }
        }

        /**
         * Creates a PNG texture from raw bytes.
         * @param bytes PNG image bytes
         * @return the texture
         */
        public static Texture png(byte[] bytes) {
            return new Texture(Objects.requireNonNull(bytes, "bytes"), "image/png", null);
        }

        /**
         * Creates a texture backed by raw bytes and an explicit MIME type.
         * @param bytes image bytes
         * @param contentType image MIME type
         * @return the texture
         */
        public static Texture of(byte[] bytes, String contentType) {
            return new Texture(Objects.requireNonNull(bytes, "bytes"), Objects.requireNonNull(contentType, "contentType"), null);
        }

        /**
         * Creates a texture that redirects the browser to an external URL.
         * @param redirectUrl external image URL
         * @return the texture
         */
        public static Texture url(String redirectUrl) {
            return new Texture(null, null, Objects.requireNonNull(redirectUrl, "redirectUrl"));
        }

        /**
         * Returns a copy of the image bytes.
         * @return image bytes or null for a redirect
         */
        @Override
        public byte @Nullable [] bytes() {
            return bytes == null ? null : bytes.clone();
        }
    }
}
