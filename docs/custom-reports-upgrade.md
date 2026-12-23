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

This block gives their files the names that keep report files private whether or not
a record points at them. Media ids are numbered per library and these templates
don't say which library they came from, so for templates of an unknown library it
renames files with their ids and old names in every schema that has a
`digital_media` table. That includes schemas of removed libraries still in the
database, and PDFs stored in a library other than the template's. For templates of a
removed library it renames only in that library's schema. Other files are left
alone, and running it again changes nothing.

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
            'WITH orphan AS (
                 SELECT r.id, r.digital_media_id
                 FROM global.report r
                 WHERE (r.schema IS NULL OR btrim(r.schema) IN ('''', ''global'')
                        OR (r.schema = %L
                            AND r.schema NOT IN (SELECT schema FROM global.schemas)))
             )
             UPDATE %I.digital_media d
             SET name = CASE d.name
                            WHEN ''report.jrxml'' THEN ''biblivre-report-template.jrxml''
                            ELSE ''biblivre-report-fill.pdf''
                        END
             WHERE (d.name = ''report.jrxml''
                    AND d.id IN (SELECT digital_media_id FROM orphan))
                OR (d.name = ''report.pdf''
                    AND d.id IN (SELECT f.digital_media_id FROM global.report_fill f
                                 JOIN orphan o ON o.id = f.report_id))',
            s.schema, s.schema);
        GET DIAGNOSTICS renamed = ROW_COUNT;

        IF renamed > 0 THEN
            RAISE NOTICE '%: % files made private', s.schema, renamed;
        END IF;
    END LOOP;
END $$;
```

An unrelated file uploaded as exactly `report.jrxml` or `report.pdf` whose id matches
one of these templates or their PDFs is renamed too, and becomes private. The notices
give a count per library if you want to check.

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
