# Code rules (detail)

Detail for the code rules in the root CLAUDE.md; some rules here have no CLAUDE.md entry.

- Line endings: they differ by machine (many files are CRLF on Windows). Edit with the Edit tool; if you script a replacement, match the file's line endings and check the diff for whole-file changes.
- COUNT queries: use `findLongByJpql`, never `findDoubleByJpql` (it silently returns 0.0).
- Date-time ranges: `findByJpql(jpql, params)` binds every `Date` as `TemporalType.DATE`, so an end-of-day `toDate` becomes 00:00 and today's rows vanish (#25526). Pass `TemporalType.TIMESTAMP`. If running the query fails, the `TemporalType` overload throws, where the 2-arg one catches it and returns an empty list; when you switch an existing caller, check what its callers do with an exception (#25778).
- create() vs edit(): `edit()` merges a copy and leaves the object without an id, so every later save of it, or of anything pointing to it, inserts another row (#25200: one cancel wrote 7 bills).
- Id lists: EclipseLink serialises the entities for `b in :bills`, so the query silently matches nothing for a root entity. Use `b.id in :billIds`.
- Business errors from a `@Stateless` service: a plain `IllegalStateException`/`IllegalArgumentException` reaches the JSF controller or REST class as `EJBException`, so its `catch` never fires and the user sees no message. Throw an `@ApplicationException(rollback = true)` exception.
- Reads inside a transactional write: use a `findByJpql` overload that throws (for example the one with a `Map<String, TemporalType>`). The 2-arg one returns an empty list on a query error, so the method skips its writes and commits a half-done save (#26389). Put every `Date` parameter in that map with the `TemporalType` the query needs; a `Date` missing from the map is bound with no type.
- Sibling copies: when you fix a bug in one controller or page, grep its sibling copies (Pharmacy, Lab, Store and similar) and fix them in the same commit.
- New caller of an existing inner method: first list every guard the old callers run before they call it (approval gates in the navigate method, already-settled checks, payment-method checks). Run each guard in the new caller too, or record in the PR why it does not apply. Guards often sit in the page action, not in the locked method.
- Changing how a money figure is counted: before coding, grep every reader of that figure: the field, the getter, and every query that sums the same rows (reports, prints, dashboards, receipt pages). List them in the PR with a verdict for each (changed, unchanged and why). Check each display for a clamp (`Math.max(0, ...)`, `rendered="... gt 0"`) that would hide a negative.
