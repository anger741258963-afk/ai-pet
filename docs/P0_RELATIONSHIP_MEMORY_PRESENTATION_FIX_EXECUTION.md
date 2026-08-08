# P0 Relationship Memory Presentation Fix

## Real-data audit (2026-07-19)

The simulator pet `PET_DEF840DBF5F347AA` had distinct records, rather than
three identical rows: `UNRESOLVED_CLUE` rows for `FAINT_BLUE_LIGHT` and
`SMALL_FOOTPRINTS`, plus a `PET_EXPERIENCE` row for the same event. These rows
are rule-engine facts and had no user-facing `display_content`/natural text.
`RelationshipCoreService` returned every non-expired `pet_memory` row and
`UiFactText.memoryText` replaced each missing display string with
`一件它认真记住的事。`; the Flutter list then correctly rendered the three
server rows. This was a server visibility/formatter defect, not a Flutter
duplicate-rendering defect.

The same audit also found the adoption row stored as `SHARED_IMPORTANT_EVENT`
with `subject=ADOPTION`, `petName` and legacy text `主人为我取了名字：…`.
The local QA database had six historical active adoption rows with
`is_user_confirmed=0`; they were safely corrected to confirmed because the
adoption action itself is explicit. The audited pet's adoption row (`3299`) is
now `ACTIVE + is_user_confirmed=1`. The duplicate-key inspection returned no
active/candidate duplicate key for that pet.

## Fix

- The API now exposes only product-visible memory types with a valid natural
  language formatter. `PET_EXPERIENCE`, `UNRESOLVED_CLUE`, `NPC_RELATION`,
  `OPEN_TOPIC`, and `USER_UPCOMING_EVENT` remain authoritative world facts but
  are not relationship-memory cards.
- Grouping checks `memory_status=CANDIDATE` **or** `is_user_confirmed=false`
  before type. The fixed order is 待你确认 → 关于你 → 关于我们 → 它形成的习惯.
  Forgotten, rejected, superseded, expired and sensitive rows are absent.
- `UiFactText.memoryTextOrNull` is the server-only presentation boundary for
  the list. It returns no display value for unknown/internal content, so the
  formal list cannot use the generic placeholder. Adoption renders as
  `你为我取了名字“三百”。`.
- Candidate and active writes now share a per-pet database lock and lookup,
  preventing a candidate/active pair with the same dedup key from being
  created by concurrent requests. A later active fact promotes its matching
  candidate rather than creating another card.
- Adoption is an explicit completed user action. New adoption rows are created
  as confirmed, and the schema initializer safely promotes historical active
  adoption rows that were incorrectly left unconfirmed.
- Flutter cards show `待你确认` or `已记住` (and `重要` when applicable).
  Candidates offer 确认记住 / 修改 / 不记住. Confirmed memories offer
  标记重要 / 修改 / 忘记这件事. Forget is an error-semantic, confirmed action.
  Failed operations retain the card and show an actionable inline error.

## Existing QA duplicate cleanup

No production or real-user row is automatically deleted. For an intentionally
created QA account only, inspect duplicates first:

```sql
SELECT pet_id, memory_type, dedup_key, COUNT(*) AS count, GROUP_CONCAT(id ORDER BY id) AS ids
FROM pet_memory
WHERE memory_status IN ('ACTIVE', 'CANDIDATE')
  AND dedup_key IS NOT NULL AND dedup_key <> ''
  AND pet_id IN (
    SELECT p.id FROM pet p JOIN `user` u ON u.id=p.user_id
    WHERE u.test_code LIKE 'MOCK:qa_%'
  )
GROUP BY pet_id, memory_type, dedup_key
HAVING COUNT(*) > 1;
```

After reviewing each result, retain the most recently updated row and mark
only exact same-type, same-key QA duplicates as `SUPERSEDED` (never delete
them). Do not merge rows with a null key or different event-specific keys;
those may be separate real experiences.

```sql
UPDATE pet_memory duplicate
JOIN (
  SELECT pet_id, memory_type, dedup_key,
         COALESCE(MAX(CASE WHEN memory_status = 'ACTIVE' THEN id END), MAX(id)) AS keeper_id
  FROM pet_memory
  WHERE memory_status IN ('ACTIVE', 'CANDIDATE')
    AND dedup_key IS NOT NULL AND dedup_key <> ''
  GROUP BY pet_id, memory_type, dedup_key
  HAVING COUNT(*) > 1
) keeper
  ON keeper.pet_id = duplicate.pet_id
 AND keeper.memory_type = duplicate.memory_type
 AND keeper.dedup_key = duplicate.dedup_key
 AND duplicate.id <> keeper.keeper_id
JOIN pet p ON p.id = duplicate.pet_id
JOIN `user` u ON u.id = p.user_id
SET duplicate.memory_status = 'SUPERSEDED',
    duplicate.superseded_by_id = keeper.keeper_id,
    duplicate.updated_at = NOW(3)
WHERE u.test_code LIKE 'MOCK:qa_%'
  AND duplicate.memory_status IN ('ACTIVE', 'CANDIDATE')
  AND duplicate.dedup_key IS NOT NULL AND duplicate.dedup_key <> '';
```

Run the inspection query again before committing the cleanup transaction.

## Verification

- `cd server-java && mvn test` — PASS, 190 tests.
- `cd flutter-client && dart format .` — PASS.
- `cd flutter-client && flutter analyze` — PASS.
- `cd flutter-client && flutter test` — PASS, 162 tests.

Coverage includes internal-memory suppression and natural adoption/advice copy
on the server, plus candidate/confirmed card states and the destructive forget
confirmation on Flutter.
