# Upgrading custom reports

## Release note

Custom report templates are now tied to their library and checked more strictly.

- **Re-upload your templates.** Templates are now stored as JRXML and compiled with
  JasperReports 7. JRXML files made for JasperReports 6 (for example, in an older
  Jaspersoft Studio) are converted automatically on upload.
- **Each library sees only its own templates.** A template uploaded before this
  version without a library recorded no longer appears anywhere. Re-upload it from
  the library that uses it. The steps below list those templates and remove them
  while keeping their files private.
- **Template queries are restricted.** A query must be a single `SELECT` (or
  `WITH ... SELECT`) that reads only the library's own tables, unqualified by schema,
  and calls only common aggregate, window, text, number and date functions. It may
  not read `logins`, the system catalogs (`pg_*`, `information_schema`) or other
  libraries. Dollar quoting (`$$`), backslashes, `E''`/`U&''` strings and nested
  comments are refused.
- **Report generation is bounded.** Each SQL query of a report may run for at most
  60 seconds and return at most 10,000 rows, and the PDF may not exceed 20 MiB. A
  report over any of these limits is refused with a message that says which one; rows
  are never left out. To total more than 10,000 rows, such as in a crosstab, aggregate
  them in the query (`GROUP BY`).
  Compiling and rendering the PDF have no time limit of their own. At most 2 reports
  are generated at once per library (4 across the server); further requests ask the
  user to try again shortly.
- **Report file names are reserved.** Report templates and generated PDFs are stored
  as `biblivre-report-template.jrxml` and `biblivre-report-fill.pdf`. A file uploaded
  under one of these names, before or after the upgrade, is stored as
  `upload-biblivre-report-…` instead, so it is never taken for a report's file.
  Links to such a file shared before the upgrade stop working, because a media link
  includes the file name; copy the file's link again from where it was uploaded.
- **Reports generated before the upgrade must be generated again.** Their PDFs are
  kept private but no longer offered for download, because before this version a PDF
  could be stored in another library and its file cannot be told apart for sure.
- **Reports wait for the library's upgrade.** If the upgrade of a library fails, it
  runs again at the next start, and until it succeeds that library cannot upload
  templates or generate reports. The server log says why the upgrade failed.
- **Error messages are generic.** When a report fails, the user sees a fixed message;
  the database's own message is written to the server log.

## Removing templates without a library

Templates in `global.report` whose `schema` is empty or `global`, or names a library
that no longer exists, can no longer be listed, filled or deleted from the
application.

**Do not delete these records before running the first step below.** Their template
files and generated PDFs stay in the `digital_media` tables. Before this version
they were stored as `report.jrxml` and `report.pdf`, and only these records keep
such files off the public media link: a generated PDF can hold patron data, and media
ids are sequential. Leaving the records in place is safe; they are hidden and keep
their files private.

Back up the database first. Then list them:

```sql
SELECT r.id, r.name, r.schema, r.digital_media_id,
       (SELECT count(*) FROM global.report_fill f WHERE f.report_id = r.id) AS fills
FROM global.report r
WHERE r.schema IS NULL
   OR btrim(r.schema) IN ('', 'global')
   OR r.schema NOT IN (SELECT s.schema FROM global.schemas s)
ORDER BY r.id;
```

### 1. Make their files private

The upgrade renames report files stored under the old names to names that keep them
private whether or not a record points at them, in every current library. It
matches each library's files against every report and fill, because before this
version a report could be generated from any library, so its PDFs may be in another
one. Libraries that were removed but whose schema is still in the database are not
updated, so run this block, which does the same in every schema that has a
`digital_media` table. Other files are left alone, and running it again changes
nothing.

```sql
DO $$
DECLARE
    s record;
    renamed integer;
BEGIN
    FOR s IN
        SELECT n.nspname AS schema
        FROM pg_namespace n
        JOIN pg_class c ON c.relnamespace = n.oid
        WHERE c.relname = 'digital_media' AND c.relkind = 'r'
    LOOP
        EXECUTE format(
            'UPDATE %I.digital_media
             SET name = CASE name
                            WHEN ''report.jrxml'' THEN ''biblivre-report-template-legacy.jrxml''
                            ELSE ''biblivre-report-fill-legacy.pdf''
                        END
             WHERE (name = ''report.jrxml''
                    AND id IN (SELECT digital_media_id FROM global.report))
                OR (name = ''report.pdf''
                    AND id IN (SELECT digital_media_id FROM global.report_fill))',
            s.schema);
        GET DIAGNOSTICS renamed = ROW_COUNT;

        IF renamed > 0 THEN
            RAISE NOTICE '%: % files made private', s.schema, renamed;
        END IF;
    END LOOP;
END $$;
```

An unrelated file uploaded as exactly `report.jrxml` or `report.pdf` whose id matches
a report or a generated PDF is renamed too, and becomes private. The application never
deletes files under the names this step gives (`biblivre-report-template-legacy.jrxml`
and `biblivre-report-fill-legacy.pdf`), including when a report is deleted, because
which library such a file belongs to is not known for sure.

### 2. Delete the records

The transaction ends in `ROLLBACK`, so running it as is changes nothing: check that
the count matches the list above, then change `ROLLBACK` to `COMMIT` and run it again.

```sql
BEGIN;

DELETE FROM global.report r
WHERE r.schema IS NULL
   OR btrim(r.schema) IN ('', 'global')
   OR r.schema NOT IN (SELECT s.schema FROM global.schemas s);

ROLLBACK; -- change to COMMIT once the count above is right
```

The files stay in place, private, and keep taking up space.

## Going back to the previous version

The upgrade renames report files and stores templates in a format the previous
version cannot read, and the previous version expects the files under their old
names. Re-uploading templates does not help it either. To go back, restore the
database and the media storage from the backups taken before the upgrade. Templates
uploaded and reports generated after the upgrade are lost, as is anything else
changed since the backup.
