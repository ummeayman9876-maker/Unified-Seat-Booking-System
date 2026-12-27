#!/bin/sh
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac -cp lib/h2.jar -d out $(find src test -name '*.java')
java -cp "out:lib/h2.jar" com.usbs.SystemTest
