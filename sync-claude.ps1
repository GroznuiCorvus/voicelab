# VoiceLab — копирует память и журналы чата Claude Code этого проекта в папку .claude-sync (для git).
# Запускать в папке проекта перед git commit / git push:
#   powershell -ExecutionPolicy Bypass -File sync-claude.ps1

$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
# Claude Code хранит данные проекта в ~/.claude/projects/<путь, где все символы кроме букв и цифр заменены на ->
$encoded = ($project -replace '[^A-Za-z0-9]', '-')
$claudeProjects = Join-Path $env:USERPROFILE '.claude\projects'
$sources = Get-ChildItem $claudeProjects -Directory | Where-Object { $_.Name -ieq $encoded }
if (-not $sources) {
    Write-Host "Не найдена папка Claude Code для проекта ($encoded) в $claudeProjects" -ForegroundColor Yellow
    exit 1
}

$dest = Join-Path $project '.claude-sync'
New-Item -ItemType Directory -Force (Join-Path $dest 'sessions') | Out-Null
New-Item -ItemType Directory -Force (Join-Path $dest 'memory') | Out-Null

foreach ($src in $sources) {
    Get-ChildItem $src.FullName -Filter *.jsonl -File | ForEach-Object {
        Copy-Item $_.FullName (Join-Path $dest 'sessions') -Force
        Write-Host "чат:    $($_.Name)  $([math]::Round($_.Length / 1MB, 1)) МБ"
    }
    $memory = Join-Path $src.FullName 'memory'
    if (Test-Path $memory) {
        Copy-Item (Join-Path $memory '*') (Join-Path $dest 'memory') -Recurse -Force
        Write-Host "память: $((Get-ChildItem $memory -File).Count) файл(ов)"
    }
}
Write-Host "Готово: $dest. Теперь git add -A; git commit; git push" -ForegroundColor Green
