#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
classes="$(mktemp -d)"
trap 'rm -rf -- "$classes"' EXIT
javac -encoding UTF-8 -d "$classes" SiteTest.java ../app/src/main/java/cloud/applicat/jlptpractice/Site.java
java -cp "$classes" cloud.applicat.jlptpractice.SiteTest
node --test export.test.mjs
