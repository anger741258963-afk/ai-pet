#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FILE="${1:?usage: tools/story-definition-validate.sh <definition.json>}"
cd "$ROOT/server-java"
mvn -q spring-boot:run -Dspring-boot.run.arguments="--spring.main.web-application-type=none --story.definition.command=validate --story.definition.file=$FILE"
