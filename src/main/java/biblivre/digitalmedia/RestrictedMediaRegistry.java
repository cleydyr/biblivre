package biblivre.digitalmedia;

/**
 * Tells the public {@code DigitalMediaController} download which media of the current library it
 * must not serve, because another feature serves them behind its own authorization.
 */
public interface RestrictedMediaRegistry {
    boolean isRestricted(int mediaId, String name);
}
