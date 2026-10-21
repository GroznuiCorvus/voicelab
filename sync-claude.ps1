# VoiceLab — копирует память и журналы чата Claude Code этого проекта в папку .claude-sync (для git).
# Журналы чата сжимаются (gzip) и режутся на части по 40 МБ (.jsonl.gz.part01, .part02, …):
# GitHub не принимает файлы больше 100 МБ, а журнал со скриншотами быстро растёт и сжимается плохо.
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
        $sessions = Join-Path $dest 'sessions'
        # Убрать прежние копии этого журнала: несжатую, сжатую целиком и старые части
        $name = $_.Name
        Get-ChildItem $sessions -File | Where-Object { $_.Name -eq $name -or $_.Name -like "$name.gz*" } | Remove-Item

        $buffer = New-Object System.IO.MemoryStream
        $in = [System.IO.File]::OpenRead($_.FullName)
        $zip = New-Object System.IO.Compression.GZipStream($buffer, [System.IO.Compression.CompressionLevel]::Optimal, $true)
        try { $in.CopyTo($zip) } finally { $zip.Dispose(); $in.Dispose() }
        $bytes = $buffer.ToArray()
        $buffer.Dispose()

        $partSize = 40MB
        $parts = [math]::Max(1, [math]::Ceiling($bytes.Length / $partSize))
        for ($i = 0; $i -lt $parts; $i++) {
            $part = Join-Path $sessions ('{0}.gz.part{1:D2}' -f $name, ($i + 1))
            $count = [math]::Min($partSize, $bytes.Length - $i * $partSize)
            $out = [System.IO.File]::Create($part)
            try { $out.Write($bytes, $i * $partSize, $count) } finally { $out.Dispose() }
            (Get-Item $part).LastWriteTime = $_.LastWriteTime   # по времени restore-claude.ps1 решает, какой журнал новее
        }
        Write-Host "чат:    $name  $([math]::Round($_.Length / 1MB, 1)) МБ → $([math]::Round($bytes.Length / 1MB, 1)) МБ, частей: $parts"
    }
    $memory = Join-Path $src.FullName 'memory'
    if (Test-Path $memory) {
        Copy-Item (Join-Path $memory '*') (Join-Path $dest 'memory') -Recurse -Force
        Write-Host "память: $((Get-ChildItem $memory -File).Count) файл(ов)"
    }
}
Write-Host "Готово: $dest. Теперь git add -A; git commit; git push" -ForegroundColor Green
