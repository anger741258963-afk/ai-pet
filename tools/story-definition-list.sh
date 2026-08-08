#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/server-java"
mvn -q spring-boot:run -Dspring-boot.run.arguments="--spring.main.web-application-type=none --story.definition.command=list"
