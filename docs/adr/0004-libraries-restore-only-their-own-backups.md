# Libraries restore only their own backups

Libraries of one installation share the backup folder, so with multiple libraries enabled a library may list, restore, download or follow only backups that belong to it. The server enforces this for data and media files; a refused file is answered as "not found". The global administration sees every backup, and single-library installations are not restricted.

A backup belongs to a library when that library is the only one in its `backup.meta`, not counting `global`, which older library backups also have. An uploaded file instead belongs to the library that uploaded it, whatever name it was taken under: the server stores it as `upload-<library>-<uuid>`.

A library's backup no longer includes the `global` schema when multiple libraries are enabled: it holds the global administration's data, including its logins. Backups taken before this are downloaded by a library without it. Backups taken by the global administration or by a single-library installation still include it.

A backup's content is not trusted either, whoever restores it. Only the statements `pg_dump` writes for a Biblivre schema run, and only on the schema being restored; anything else stops the restore and the previous data stays. Media locations in the backup are discarded, and only media that comes in the backup gets a new one.

## Considered Options

- **Match `backup.meta` only**: a library could not restore its backup from another installation, where it had another name
- **Let a library pick itself out of a backup of several libraries**: such a file holds the other libraries' data and names
- **A backup folder per library**: moves existing backups, and custom `general.backup_path` values would still be shared
- **Metadata, overridden by the uploader** (chosen): whoever uploads a backup already has that file, so its name inside doesn't need to match

For reading the backup's statements:

- **Our own tokenizer and grammar**: one more SQL parser to maintain, and where it reads a statement differently from PostgreSQL, a check can be bypassed
- **JSqlParser**, already used for reports: does not read `COPY ... FROM stdin`, and returns some expressions as plain text
- **pg-parser** (chosen): PostgreSQL's own parser, compiled to WebAssembly and run inside the JVM, so nothing native to install

## Consequences

- To restore a backup taken under another library name, a library uploads it, or the global administration restores it into that library
- A library can't restore from a backup of several libraries that is in the folder; the global administration can
- Ownership goes by library name, so a new library that reuses a deleted library's name sees the old one's backups
- A library can't upload a backup of several libraries, since nothing says which one should replace its data; the global administration can restore it
- A library backup restored into a single-library installation keeps that installation's own global settings
- Files uploaded before this decision have no owner in their name and follow `backup.meta`
- An update that adds a new kind of database object must be added to `BackupStatementChecker`, or new backups can't be restored; `RestoreFromPgDumpTest` fails until then
- `BackupStatementChecker` names the fields of the parse tree that may be set; an update of pg-parser that renames one fails its tests
- Backups of a schema with objects added by hand, such as views, are refused
