# Upgrading custom reports

## Release note

Custom report templates are now tied to their library and checked more strictly.

- **Re-upload your templates.** Templates are now stored as JRXML and compiled with
  JasperReports 7. JRXML files made for JasperReports 6 (for example, in an older
  Jaspersoft Studio) are converted automatically on upload.
- **Each library sees only its own templates.** A template uploaded before this
  version without a library recorded no longer appears anywhere. Re-upload it from
  the library that uses it. The steps below list those templates and remove them
  with their files.
- **Template queries are restricted.** A query must be a single `SELECT` (or
  `WITH ... SELECT`) that reads only the library's own tables, unqualified by schema,
  and calls only common aggregate, window, text, number and date functions. It may
  not read `logins`, the system catalogs (`pg_*`, `information_schema`) or other
  libraries. Dollar quoting (`$$`), backslashes, `E''`/`U&''` strings and nested
  comments are refused.
- **Report generation is bounded.** A report may run for at most 60 seconds and print
  at most 10,000 rows, and the PDF may not exceed 20 MiB. At most 2 reports are
  generated at once per library (4 across the server); further requests ask the user
  to try again shortly.
- **Error messages are generic.** When a report fails, the user sees a fixed message;
  the database's own message is written to the server log.

## Removing templates without a library

Templates in `global.report` whose `schema` is empty or `global`, or names a library
that no longer exists, can no longer be listed, filled or deleted from the
application.

**Do not delete these records with plain SQL while their files may still exist.**
Their template files and generated PDFs stay in the `digital_media` table of the
library they were uploaded in, and only these records keep those files off the
public media link: a generated PDF can hold patron data, and media ids are
sequential. Leaving the records in place is safe; they are hidden and keep their
files private.

To remove them properly, assign each template to its library, then delete it from
that library's report page, which deletes its files as well.

Back up the database first. Then list them:

```sql
SELECT r.id, r.name, r.schema, r.digital_media_id,
       (SELECT count(*) FROM global.report_fill f WHERE f.report_id = r.id) AS fills,
       CASE
           WHEN r.schema IS NULL OR btrim(r.schema) IN ('', 'global') THEN 'unknown library'
           WHEN EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname = r.schema)
               THEN 'removed library, schema still in the database'
           ELSE 'removed library, schema dropped'
       END AS situation
FROM global.report r
WHERE r.schema IS NULL
   OR btrim(r.schema) IN ('', 'global')
   OR r.schema NOT IN (SELECT s.schema FROM global.schemas s)
ORDER BY r.id;
```

### Templates of an unknown library

Media ids are numbered per library, so the same id can exist in several libraries.
Before this version, templates were stored as `report.jrxml` and PDFs as
`report.pdf`. This block reports which library holds files with those names and ids
for each template; it changes nothing:

```sql
DO $$
DECLARE
    r record;
    s record;
    has_template boolean;
    pdfs integer;
BEGIN
    FOR r IN
        SELECT id, name, digital_media_id,
               (SELECT count(*) FROM global.report_fill f WHERE f.report_id = report.id) AS fills
        FROM global.report
        WHERE schema IS NULL OR btrim(schema) IN ('', 'global')
    LOOP
        FOR s IN SELECT schema FROM global.schemas LOOP
            EXECUTE format(
                'SELECT EXISTS (SELECT 1 FROM %I.digital_media
                                WHERE id = $1 AND name = ''report.jrxml''),
                        (SELECT count(*) FROM %I.digital_media d
                         JOIN global.report_fill f ON f.digital_media_id = d.id
                         WHERE f.report_id = $2 AND d.name = ''report.pdf'')',
                s.schema, s.schema)
            INTO has_template, pdfs
            USING r.digital_media_id::integer, r.id;

            IF has_template OR pdfs > 0 THEN
                RAISE NOTICE 'template % (%): library "%" holds its file: %, and % of its % PDFs',
                    r.id, r.name, s.schema, has_template, pdfs, r.fills;
            END IF;
        END LOOP;
    END LOOP;
END $$;
```

For each template, take the library that holds its file and its PDFs, assign the
template to it, and check that one row was updated:

```sql
UPDATE global.report SET schema = 'library_schema' WHERE id = 123;
```

Then open that library's report page, where the template now appears, and delete
it. If no library holds its files, they are already gone and the record can be
deleted: `DELETE FROM global.report WHERE id = 123;`.

Assign a template only to the library the block names. Deleting it removes the
media with its ids from that library, whatever they are.

If the block names more than one library for the same template, the ids alone don't
tell which one it came from. Compare the `created` column of those rows in each
library's `digital_media` with when the template was uploaded and its reports
generated, and assign it only once you are sure. If you can't tell, leave the record
in place: while it exists, files with its ids and old names stay private in every
library.

### Templates of a removed library

If the library's schema was dropped, its files went with it, and the records can be
deleted. The transaction ends in `ROLLBACK`, so running it as is changes nothing:
check the count it reports, then change `ROLLBACK` to `COMMIT` and run it again.

```sql
BEGIN;

DELETE FROM global.report r
WHERE r.schema IS NOT NULL
  AND btrim(r.schema) NOT IN ('', 'global')
  AND r.schema NOT IN (SELECT s.schema FROM global.schemas s)
  AND NOT EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname = r.schema);

ROLLBACK; -- change to COMMIT once the count above is right
```

If the schema is still in the database, its files are too: leave those records in
place, so the files stay private if the library is added back.
