#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
command -v javac >/dev/null 2>&1 || { echo "Necesitas un JDK 8 o superior (javac)."; exit 1; }
mkdir -p out
javac -source 1.8 -target 1.8 -encoding UTF-8 -d out src/streamflix/*.java
java -cp out streamflix.Main
