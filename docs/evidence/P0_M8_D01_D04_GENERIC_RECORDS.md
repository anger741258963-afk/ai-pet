# P0-M8 D01-D04 GenericStoryEngine Evidence

Evidence captured on 2026-07-16 against the local real MySQL `ai_pet` database by
running `CLEANUP=0 ./tools/s17-story-engine-migration-smoke.sh`. The retained
test identity is `s17-story-engine-return-1784131896-1992`; the pet is
`PET_D3886E4B95F84D19` (`pet.id=385`). The migration fixture uses
`chapter_cycle=99`, so the production-shaped D01-D04 chain below is deliberately
filtered to `chapter_cycle=1`.

## Instance snapshot

```sql
SELECT r.id, r.event_id,
       JSON_UNQUOTE(JSON_EXTRACT(r.structured_result_json, '$.engineType')) AS engine_type,
       JSON_UNQUOTE(JSON_EXTRACT(r.structured_result_json, '$.definitionVersion')) AS definition_version,
       r.status,
       JSON_UNQUOTE(JSON_EXTRACT(r.structured_result_json, '$.phase')) AS phase,
       JSON_UNQUOTE(JSON_EXTRACT(r.structured_result_json, '$.finalResult')) AS final_result
FROM pet_event_record r
WHERE r.pet_id = 385
  AND r.chapter_cycle = 1
  AND r.event_id IN (
    'D01_FOREST_BLUE_LIGHT',
    'D02_INJURED_XIAOLING',
    'D03_XIAOLING_DEPARTURE',
    'D04_BLUE_THREAD_INVESTIGATION'
  )
ORDER BY r.id;
```

| id | event_id | engine_type | definition_version | status | phase | final_result |
|---:|---|---|---:|---|---|---|
| 618 | D01_FOREST_BLUE_LIGHT | GENERIC | 1 | COMPLETED | COMPLETED | CAREFUL_OBSERVE |
| 619 | D02_INJURED_XIAOLING | GENERIC | 1 | COMPLETED | COMPLETED | RESCUE_HOME |
| 620 | D03_XIAOLING_DEPARTURE | GENERIC | 1 | COMPLETED | COMPLETED | RETURN_TO_FOREST |
| 630 | D04_BLUE_THREAD_INVESTIGATION | GENERIC | 1 | COMPLETED | COMPLETED | FOUND_FIBER_CLUSTER |

Each event has exactly one distinct record and exactly one related
`PET_EXPERIENCE` memory. The authenticated `GET /api/pets/{petNo}/ai-usage`
response reported `requestCount=0`, confirming deterministic story fact replies
did not call the model provider.

## Router evidence

The live service emitted structured route logs for every phase. Representative
D04 lines for record 630 were:

```text
storyEngineRoute storyCode=D04_BLUE_THREAD_INVESTIGATION eventRecordId=630 engineType=GENERIC definitionVersion=1 phase=CLUE_OBSERVATION userId=417 petNo=PET_D3886E4B95F84D19 routeResult=CREATE_OR_NOOP
storyEngineRoute storyCode=D04_BLUE_THREAD_INVESTIGATION eventRecordId=630 engineType=GENERIC definitionVersion=1 phase=INVESTIGATION_ACTION userId=417 petNo=PET_D3886E4B95F84D19 routeResult=GENERIC_ADVICE_APPLIED
storyEngineRoute storyCode=D04_BLUE_THREAD_INVESTIGATION eventRecordId=630 engineType=GENERIC definitionVersion=1 phase=COMPLETED userId=417 petNo=PET_D3886E4B95F84D19 routeResult=GENERIC_ADVANCE
```

The explicit historical compatibility fixture emitted
`engineType=LEGACY definitionVersion=0 routeResult=LEGACY_ADVANCE`; no Generic
instance was routed to a Legacy adapter.

## Acceptance output

The retained run output is `/tmp/p0-m8-s17-cleanup0.log`. It records PASS for:

- all four published v1 definitions;
- D01-D04 completed Generic records, final results, idempotency, and Provider=0;
- D04 return/stay/recovery branches;
- D04 ownership isolation and real MySQL concurrency races;
- idempotent same-version definition publishing;
- `TEST_GENERIC_STORY_V1`;
- explicit unbound Legacy fixture execution.

The retained `s17-story-engine-*` rows existed only for this evidence capture
and were deleted during final P0-M8 cleanup after this snapshot was recorded.
