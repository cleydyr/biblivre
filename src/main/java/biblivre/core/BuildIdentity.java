package biblivre.core;

import java.time.Instant;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;
import org.springframework.stereotype.Component;

/**
 * Tells one build of Biblivre apart from another. The Maven version stays the same across many
 * deploys, so the git commit (or, failing that, the build time) is what distinguishes them.
 */
@Component
public class BuildIdentity {

    private final String release;
    private final String assetVersion;

    @Autowired
    public BuildIdentity(
            ObjectProvider<BuildProperties> buildProperties,
            ObjectProvider<GitProperties> gitProperties) {
        this(buildProperties.getIfAvailable(), gitProperties.getIfAvailable());
    }

    public BuildIdentity(BuildProperties buildProperties, GitProperties gitProperties) {
        String commit = gitProperties != null ? gitProperties.getShortCommitId() : null;
        Instant builtAt = buildProperties != null ? buildProperties.getTime() : null;

        this.release = release(buildProperties, commit);

        if (StringUtils.isNotBlank(commit)) {
            this.assetVersion = commit;
        } else if (builtAt != null) {
            this.assetVersion = String.valueOf(builtAt.getEpochSecond());
        } else {
            this.assetVersion = null;
        }
    }

    private static String release(BuildProperties buildProperties, String commit) {
        if (buildProperties == null || StringUtils.isBlank(buildProperties.getVersion())) {
            return null;
        }

        String release = "biblivre@" + buildProperties.getVersion();

        return StringUtils.isNotBlank(commit) ? release + "+" + commit : release;
    }

    /** The release error reports are tagged with, e.g. {@code biblivre@6.0.0-alpha+97a3f30}. */
    public String release() {
        return release;
    }

    /**
     * A token that changes with every build, appended to static asset URLs so browsers and proxies
     * fetch new copies after a deploy. {@code null} when the build carries no identifying data.
     */
    public String assetVersion() {
        return assetVersion;
    }
}
