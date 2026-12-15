package biblivre.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;

class BuildIdentityTest {

    static BuildProperties build(String version, String time) {
        Properties properties = new Properties();
        properties.setProperty("version", version);
        if (time != null) {
            properties.setProperty("time", time);
        }
        return new BuildProperties(properties);
    }

    static GitProperties git(String commit) {
        Properties properties = new Properties();
        properties.setProperty("commit.id", commit);
        return new GitProperties(properties);
    }

    @Test
    void releaseAndAssetVersionCarryTheCommit() {
        BuildIdentity identity =
                new BuildIdentity(
                        build("6.0.0-alpha", "2026-12-15T10:00:00Z"),
                        git("97a3f3094aa1b2c3d4e5f60718293a4b5c6d7e8f"));

        assertEquals("biblivre@6.0.0-alpha+97a3f30", identity.release());
        assertEquals("97a3f30", identity.assetVersion());
    }

    @Test
    void withoutGitTheBuildTimeStillChangesAssetUrls() {
        BuildIdentity identity =
                new BuildIdentity(build("6.0.0-alpha", "2026-12-15T10:00:00Z"), null);

        assertEquals("biblivre@6.0.0-alpha", identity.release());
        assertEquals("1797328800", identity.assetVersion());
    }

    @Test
    void withoutBuildDataThereIsNothingToTag() {
        BuildIdentity identity = new BuildIdentity((BuildProperties) null, null);

        assertNull(identity.release());
        assertNull(identity.assetVersion());
    }
}
