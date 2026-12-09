package biblivre.core.utils;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class PgDumpCommandTest {

    @Test
    void getCommands_leavesOwnersAndPrivilegesOutOfTheDump() {
        PgDumpCommand command =
                new PgDumpCommand(
                        new File("/usr/bin/pg_dump"),
                        InetSocketAddress.createUnresolved("localhost", 5432),
                        StandardCharsets.UTF_8,
                        PgDumpCommand.Format.PLAIN,
                        "single",
                        new File("/tmp/single.schema.b5b"),
                        true,
                        false,
                        null,
                        null);

        List<String> commands = command.getCommands();

        assertTrue(commands.contains("--no-owner"));
        assertTrue(commands.contains("--no-privileges"));
    }
}
