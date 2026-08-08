# Pet Adoption Type Selection

## Public contract

- `POST /api/pets/adopt` requires `petType`: `DOG` or `CAT`.
- `GET /api/pets/{petNo}` and `GET /api/users/me/pet` return `petType` on the embedded pet.
- A missing or unknown `petType` on a new adoption request returns the standard `400 VALIDATION_FAILED` error.

## Persistence and compatibility

The established `pet.species` column remains the single authoritative stored type; no duplicate `pet_type` column is introduced. New adoptions write the requested enum value to that column. The read mapper treats historical null or missing values as `DOG`, while Flutter also renders a response without `petType` as `DOG`.

The existing unique `pet.user_id` constraint and `PetService.adopt` early return preserve the one-pet-per-user rule. A later adoption request cannot change the already persisted type.

## Flutter presentation

The onboarding and standalone adoption screens require an explicit DOG/CAT card selection. Each card displays its own native Flutter layered animation. All in-app pet views resolve the saved `PetType` through `PetVisualConfigResolver`, so home, chat, onboarding chat, and profile-adjacent presentation do not branch on a hard-coded type.
