#!/usr/bin/env bash
cd "$(dirname "$0")/../.." || exit 0
grep -Eq '"stop_hook_active": *true' && exit 0
[ -n "$(git status --porcelain -- '*.java' '*.gradle' config)" ] || exit 0
failed=0
output=$(./gradlew --quiet spotlessApply 2>&1 >/dev/null) || failed=1
output+=$'\n'$(./gradlew --quiet --continue checkstyle :fabric:compileClientJava :neoforge:compileJava 2>&1 >/dev/null) || failed=1
if [ "$failed" = 1 ]; then
	printf '%s\n' "$output" | head -n 60 >&2
	exit 2
fi
