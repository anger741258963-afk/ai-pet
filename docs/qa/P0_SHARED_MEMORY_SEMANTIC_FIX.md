# P0 Shared Memory Semantic Fix

## Audit conclusion

The shared-memory API currently has stable production for only two types:

| Type | Actual producer |
| --- | --- |
| `EVENT` | A completed story or general event |
| `COMPANION` | An explicit user request in chat to remember/write something down, plus legacy `pet_diary` migration |

`RELATIONSHIP` remains a client-compatible value only. Adoption, pet naming/renaming and relationship-stage changes can create `pet_memory`, but do not create `shared_memory.RELATIONSHIP`. This task does not add such a production rule.

## Original page issue

The Flutter memory page presented `关系纪念` as a selectable shared-memory category and called `COMPANION` “日常陪伴”. It also classified every non-event/non-relationship item as companion content. That made both the category and the expected production behaviour misleading, and would have swallowed a future unknown API type into 日常陪伴.

## Changed files

- `flutter-client/lib/models/api_models.dart`
- `flutter-client/lib/features/diary/diary_pages.dart`
- `flutter-client/lib/core/widgets/app_components.dart`
- `flutter-client/test/widgets/diary_pages_test.dart`

## Product semantics after the fix

The visible filters are exactly: **全部、事件回忆、日常记录、已收藏**.

| Filter | Rule |
| --- | --- |
| 全部 | Every safely parsed item, including `RELATIONSHIP` and unknown types |
| 事件回忆 | Explicit `memoryType=EVENT`; only when type is absent, legacy `hasPetEvent=true` |
| 日常记录 | Explicit `memoryType=COMPANION`; only when type is absent and both legacy event flags are false |
| 已收藏 | Server-confirmed `isFavorite`/`favorite` items |

`RELATIONSHIP` stays parseable and appears in 全部 with the neutral label “共同回忆”; it has no dedicated filter. Unknown types also remain in 全部, receive no internal enum text, and never become 日常记录. Every user-facing `COMPANION` label is “日常记录”.

## Empty states

| Filter | Title | Action |
| --- | --- | --- |
| 全部 | 你们还没有留下共同回忆。 | 去聊天 |
| 事件回忆 | 还没有事件回忆。 | 查看今日事件 |
| 日常记录 | 还没有日常记录。 | 去聊天 |
| 已收藏 | 还没有收藏的共同回忆。 | 查看全部回忆 |

The 全部 and 日常记录 explanations state only the real paths: completed events and an explicit chat request to write something down. No pet name is hard-coded in these states.

## Validation

- Targeted widget test: `flutter test test/widgets/diary_pages_test.dart` — **10 passed**.
- `flutter analyze` — **No issues found**.
- `flutter test` — **167 passed**.
- The targeted suite covers filter labels, `EVENT`, `COMPANION`, `RELATIONSHIP`, an unknown type, each empty state, switching back from 已收藏 to 全部, and a 320px-wide viewport.

## Real-backend / simulator record

The local MySQL and authenticated API check for pet 三百 returned exactly one memory: id `29`, `memoryType=EVENT`, title “门外的蓝色微光”, `hasPetEvent=true`, and `favorite=true`. No companion row was manufactured for this task: its 日常记录 empty state is the expected acceptance case.

An iPhone 16 Plus simulator is available locally, but this run did not have an interactive simulator-control channel for signing into and navigating the existing test account. Therefore no GUI screenshot path is claimed here, and no mock-widget image is substituted for real-backend evidence. The API result above is the completed real-backend validation; the five requested visual screenshots remain a manual follow-up on that simulator.

## Explicit non-goal

This is a UI-semantic alignment only. Current automatic shared-memory production remains `EVENT` and `COMPANION`; `RELATIONSHIP` production is still not implemented.
