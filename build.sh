#!/usr/bin/env sh
# Builds and tests Abasto with nothing but a JDK (21 or newer).
set -e
cd "$(dirname "$0")"
rm -rf out out-test
javac --release 21 -Xlint:all -Werror -d out $(find src/main/java -name '*.java')
cp -r src/main/resources/. out/
javac --release 21 -Xlint:all -cp out -d out-test $(find src/test/java -name '*.java')
java -cp "out${CLASSPATH_SEP:-:}out-test" abasto.testing.TestRunner out-test
