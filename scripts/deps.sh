#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
mkdir -p .build/deps
cd .build/deps
fetch() {
  local name="${1##*/}-$2.jar"
  if [[ ! -s "$name" ]]; then
    curl -fsSL --retry 2 "https://repo.maven.apache.org/maven2/$1/$2/$name" -o "$name.part"
    mv "$name.part" "$name"
  fi
}
fetch org/nanohttpd/nanohttpd 2.3.1
fetch org/jetbrains/kotlin/kotlin-stdlib 1.9.24
fetch org/jetbrains/kotlin/kotlin-compiler-embeddable 1.9.24
fetch org/jetbrains/kotlin/kotlin-script-runtime 1.9.24
fetch org/jetbrains/kotlin/kotlin-reflect 1.6.10
fetch org/jetbrains/intellij/deps/trove4j 1.0.20200330
fetch org/jetbrains/annotations 13.0
sha256sum -c ../../scripts/deps.sha256
