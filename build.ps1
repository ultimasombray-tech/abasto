# Builds and tests Abasto with nothing but a JDK (21 or newer).
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
Remove-Item -Recurse -Force out, out-test -ErrorAction SilentlyContinue
$main = Get-ChildItem -Recurse src/main/java -Filter *.java | ForEach-Object FullName
$test = Get-ChildItem -Recurse src/test/java -Filter *.java | ForEach-Object FullName
javac --release 21 -Xlint:all -Werror -d out $main
if ($LASTEXITCODE) { exit $LASTEXITCODE }
Copy-Item -Recurse src/main/resources/* out/
javac --release 21 -Xlint:all -cp out -d out-test $test
if ($LASTEXITCODE) { exit $LASTEXITCODE }
java -cp "out;out-test" abasto.testing.TestRunner out-test
exit $LASTEXITCODE
