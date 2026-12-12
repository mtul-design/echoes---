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

$assets = Join-Path $output "Assets"
New-Item -ItemType Directory -Path $assets -Force | Out-Null
Copy-Item (Join-Path $root "Echoes.Desktop\Assets\desktop-bootstrap.js") $assets -Force
Copy-Item (Join-Path $root "Echoes.Desktop\Assets\echoes.ico") $assets -Force
$prototype = Get-ChildItem (Join-Path $root "..\prototype") -Filter "ECHOES*.html" | Select-Object -First 1
if ($prototype) {
    Copy-Item $prototype.FullName (Join-Path $assets "echoes.html") -Force
}

Write-Host ""
Write-Host "ECHOES published to: $output\ECHOES.exe"
