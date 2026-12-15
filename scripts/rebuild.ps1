<#
.SYNOPSIS
  Rebuilds the local RRP fork of discord-mcp and deploys the JAR into the Antigravity plugin folder.
#>
param(
  [string]$PluginBinDir = "$env:USERPROFILE\.gemini\config\plugins\discord-mcp\bin",
  [switch]$SkipDeploy,
  [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$mvnCmd = Join-Path $repoRoot ".tools\apache-maven-3.9.9\bin\mvn.cmd"

if (-not (Test-Path $mvnCmd)) {
  if (Get-Command mvn -ErrorAction SilentlyContinue) {
    $mvnCmd = "mvn"
  } else {
    Write-Host "Downloading portable Maven 3.9.9 into .tools/..." -ForegroundColor Cyan
    $toolsDir = Join-Path $repoRoot ".tools"
    New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null
    $mvnZip = Join-Path $toolsDir "maven.zip"
    Invoke-WebRequest -Uri "https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip" -OutFile $mvnZip -Headers @{"User-Agent"="Antigravity"}
    Expand-Archive -Path $mvnZip -DestinationPath $toolsDir -Force
    Remove-Item -Force $mvnZip
  }
}

Push-Location $repoRoot
try {
  Write-Host "Building discord-mcp JAR..." -ForegroundColor Cyan
  $mvnArgs = @("clean", "package", "-B")
  if ($SkipTests) { $mvnArgs += "-DskipTests" }
  & $mvnCmd @mvnArgs
  if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed with exit code $LASTEXITCODE"
  }
} finally {
  Pop-Location
}

$builtJar = Join-Path $repoRoot "target\discord-mcp-1.0.0.jar"
if (-not (Test-Path $builtJar)) {
  throw "Built JAR not found at $builtJar"
}

if (-not $SkipDeploy) {
  New-Item -ItemType Directory -Force -Path $PluginBinDir | Out-Null
  $targetJar = Join-Path $PluginBinDir "discord-mcp.jar"
  Copy-Item -Path $builtJar -Destination $targetJar -Force
  Write-Host "Deployed to $targetJar ($([math]::Round((Get-Item $targetJar).Length / 1MB, 2)) MB)" -ForegroundColor Green
} else {
  Write-Host "Built $builtJar (deploy skipped)" -ForegroundColor Green
}
