# VoiceLab — на новом компьютере возвращает память и журналы чата Claude Code из .claude-sync
# в ~/.claude/projects/<папка этого проекта>. После запуска перезапустите VS Code
# и откройте прошлый чат через значок истории (Past Conversations) в панели Claude.
#   powershell -ExecutionPolicy Bypass -File restore-claude.ps1

$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$src = Join-Path $project '.claude-sync'
if (-not (Test-Path $src)) {
    Write-Host "Нет папки .claude-sync — нечего восстанавливать" -ForegroundColor Yellow
    exit 1
}

# Имя папки = путь проекта, где все символы кроме букв и цифр заменены на «-».
# VS Code может передать диск строчной или заглавной буквой, поэтому кладём в оба варианта.
$encoded = ($project -replace '[^A-Za-z0-9]', '-')
$variants = @($encoded, ($encoded.Substring(0, 1).ToLower() + $encoded.Substring(1))) | Select-Object -Unique
$claudeProjects = Join-Path $env:USERPROFILE '.claude\projects'

foreach ($name in $variants) {
    $dest = Join-Path $claudeProjects $name
    New-Item -ItemType Directory -Force (Join-Path $dest 'memory') | Out-Null
    $sessions = Join-Path $src 'sessions'
    if (Test-Path $sessions) {
        Get-ChildItem $sessions -Filter *.jsonl -File | ForEach-Object {
            $target = Join-Path $dest $_.Name
            # Более новый журнал на этом компьютере не затираем
            if (-not (Test-Path $target) -or (Get-Item $target).LastWriteTime -lt $_.LastWriteTime) {
                Copy-Item $_.FullName $target -Force
            }
        }
    }
    $memory = Join-Path $src 'memory'
    if (Test-Path $memory) {
        Copy-Item (Join-Path $memory '*') (Join-Path $dest 'memory') -Recurse -Force
    }
    Write-Host "восстановлено в $dest"
}
Write-Host "Готово. Перезапустите VS Code и откройте чат через историю в панели Claude." -ForegroundColor Green
