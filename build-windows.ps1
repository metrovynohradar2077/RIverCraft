$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Install JDK 17 and set JAVA_HOME / PATH.' }
if (-not (Test-Path '.\gradlew.bat') -or -not (Test-Path '.\gradle\wrapper\gradle-wrapper.jar')) {
    $tmp = Join-Path ([System.IO.Path]::GetTempPath()) ('rivercraft-' + [guid]::NewGuid())
    New-Item -ItemType Directory -Path $tmp | Out-Null
    try {
        $url = 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.0/forge-1.20.1-47.4.0-mdk.zip'
        Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile "$tmp\mdk.zip"
        Expand-Archive "$tmp\mdk.zip" "$tmp\mdk"
        Copy-Item "$tmp\mdk\gradlew.bat" . -Force
        Copy-Item "$tmp\mdk\gradlew" . -Force
        New-Item -ItemType Directory -Path '.\gradle\wrapper' -Force | Out-Null
        Copy-Item "$tmp\mdk\gradle\wrapper\*" '.\gradle\wrapper' -Force
    } finally { Remove-Item $tmp -Recurse -Force }
}
& .\gradlew.bat build
exit $LASTEXITCODE
