# PowerShell compilation and run script for Ex6 Java simulation

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host "  Compiling Java source files..." -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# Ensure bin directory exists and is clean
if (Test-Path bin) {
    Remove-Item -Recurse -Force bin
}
New-Item -ItemType Directory -Force -Path bin | Out-Null

# Find all Java source files
$javaSources = Get-ChildItem -Recurse -Filter *.java -Path src | ForEach-Object { $_.FullName }

if ($javaSources.Count -eq 0) {
    Write-Error "No Java source files found!"
    Exit 1
}

# Compile
javac -d bin $javaSources

if ($LASTEXITCODE -ne 0) {
    Write-Error "Compilation FAILED!"
    Exit 1
}

Write-Host "Compilation successful!" -ForegroundColor Green
Write-Host ""

# Run Simulation
Write-Host "==================================================" -ForegroundColor Yellow
Write-Host "  Starting Java SOA & BPEL Simulation..." -ForegroundColor Yellow
Write-Host "==================================================" -ForegroundColor Yellow
Write-Host ""

java -cp bin com.freddiemac.soa.runner.SoaSimulationRunner

Write-Host ""
Write-Host "==================================================" -ForegroundColor Cyan
Write-Host "  Simulation Executed Successfully!" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan
