# Project Guardrails

1. Rules and the database decide world facts; AI only improves expression.
2. Cats and dogs share business logic and events.
3. Do not modify original files under `client-unity/Assets/ThirdParty/`.
4. Do not introduce microservices, MQ, Redis, or vector databases.
5. Each task should implement only what the prompt explicitly requests.
6. After completing a task, run tests and report the real results.
7. Do not expand into later stages unless explicitly requested.
