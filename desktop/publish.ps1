$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$project = Join-Path $root "Echoes.Desktop\Echoes.Desktop.csproj"
$output = Join-Path $root "dist\win-x64"

dotnet publish $project `
    -c Release `
    -r win-x64 `
    --self-contained true `
    -p:PublishSingleFile=true `
    -p:IncludeNativeLibrariesForSelfExtract=true `
    -o $output

Write-Host ""
Write-Host "ECHOES published to: $output\ECHOES.exe"
