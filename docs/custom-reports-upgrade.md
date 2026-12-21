# Upgrading custom reports

## Release note

Custom report templates are now tied to their library and checked more strictly.

- **Re-upload your templates.** Templates are now stored as JRXML and compiled with
  JasperReports 7. JRXML files made for JasperReports 6 (for example, in an older
  Jaspersoft Studio) are converted automatically on upload.
- **Each library sees only its own templates.** A template uploaded before this
  version without a library recorded no longer appears anywhere. Re-upload it from
  the library that uses it. The script below lists and removes those templates.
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

Templates in `global.report` whose `schema` is empty, or names a library that no
longer exists, can no longer be listed, filled or deleted from the application.
Their fills (`global.report_fill`) and parameters go with them, through
`ON DELETE CASCADE`.

Back up the database first. Then run the first query to see what would be removed:

```sql
SELECT r.id, r.name, r.schema, r.digital_media_id,
       (SELECT count(*) FROM global.report_fill f WHERE f.report_id = r.id) AS fills
FROM global.report r
WHERE r.schema IS NULL
   OR btrim(r.schema) = ''
   OR r.schema NOT IN (SELECT s.schema FROM global.schemas s);
```

If the list is what you expect, remove them. The transaction ends in `ROLLBACK`, so
running it as is changes nothing: check the count it reports, then change `ROLLBACK`
to `COMMIT` and run it again.

```sql
BEGIN;

DELETE FROM global.report r
WHERE r.schema IS NULL
   OR btrim(r.schema) = ''
   OR r.schema NOT IN (SELECT s.schema FROM global.schemas s);

ROLLBACK; -- change to COMMIT once the count above is right
```

This removes the database records only. The template files and generated PDFs they
pointed to stay in the `digital_media` table of the library they were uploaded from
(the `digital_media_id` column of the first query, and of `global.report_fill`).
They are no longer referenced and take up space, but are harmless; note the ids
before deleting if you want to remove them as well.
