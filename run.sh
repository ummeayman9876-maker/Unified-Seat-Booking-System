#!/bin/sh
# Compile and start the application (needs JDK 17 or newer).
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac -d out -sourcepath src src/com/usbs/Main.java
java -cp "out:lib/h2.jar" com.usbs.Main
