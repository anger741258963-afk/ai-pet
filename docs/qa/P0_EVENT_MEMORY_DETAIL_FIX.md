# P0 Event Memory Detail Fix

## Source matrix

| Page content | Source |
| --- | --- |
| Title | `SharedMemoryService` / `UiFactText.eventTitle`, persisted in `shared_memory.title` |
| Narrative | `SharedMemoryService.content`, persisted for new memories and re-rendered from the event snapshot for historical reads |
| User advice / pet decision | `pet_event_record.user_choice` / `pet_decision`, copied into `shared_memory.snapshot_json` |
| Outcome / clues | `structured_result_json.facts`, mapped by Java `UiFactText` and `SharedMemoryService` |
| Time, emotion, favourite | `shared_memory` and `shared_memory_favorite` |
| Header image and page labels | Flutter detail widget |

## D01 result branches

`CAREFUL_OBSERVE` visits the forest edge, leaves small footprints and faint blue light as clues, then returns safely. `DEEP_EXPLORE` uses the inner path and can retain the blue feather / wing-sound facts. The DTO only exposes the actual result facts present in each record; location and safe return are outcomes, not clues.

## Changes

- `UiFactText.resultText` now uses the pet's first-person voice for D01.
- `SharedMemoryService` generates D01 narrative with the actual advice direction and pet execution choice, and re-renders historical D01 details from their immutable snapshot. This is an idempotent read-compatibility repair: it does not overwrite user choice, favourite, timestamps, IDs, or other events.
- Only discovery fact codes become `clues[]`; location visit and safe return remain in the outcome.
- Flutter removes the unrelated full-width pet image and repeated event heading. Detail sections are now narrative, 你的建议, 我的选择, 事件结果, and 留下的线索 only when data exists.

## Real MySQL audit

The existing D01 memory for 三百 is `shared_memory.id=29`, with stable key `STORY_EVENT:918:EVENT_MEMORY`; its event row has `ENCOURAGE -> CAREFUL_OBSERVE` and facts `VISITED_FOREST_EDGE`, `FOUND_SMALL_FOOTPRINTS`, `SAW_FAINT_BLUE_LIGHT`, `RETURNED_SAFELY`. The read compatibility renderer therefore shows the two discovery facts as clues and does not mutate the favourite or source row.

## Validation

- Java compile: passed (`mvn -DskipTests compile`).
- Shared-memory page widget test: 10 passed.

No database migration is needed: historical detail text is generated from its persisted structured snapshot at read time, while newly produced records use the corrected source template. No D02-D04 fact is added or exposed by this change.
