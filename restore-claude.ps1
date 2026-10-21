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
        # Журналы хранятся сжатыми частями (.jsonl.gz.part01, …); старые несжатые копии (.jsonl) тоже понимаем
        $journals = Get-ChildItem $sessions -File | Where-Object { $_.Name -like '*.jsonl' -or $_.Name -like '*.jsonl.gz.part*' } |
                Group-Object { $_.Name -replace '[.]gz[.]part[0-9]+$', '' }
        foreach ($journal in $journals) {
            $target = Join-Path $dest $journal.Name
            $files = $journal.Group | Sort-Object Name
            $time = ($files | Select-Object -First 1).LastWriteTime
            # Более новый журнал на этом компьютере не затираем
            if ((Test-Path $target) -and (Get-Item $target).LastWriteTime -ge $time) { continue }
            if ($files[0].Name -like '*.jsonl') {
                Copy-Item $files[0].FullName $target -Force
                continue
            }
            # Части склеиваются по порядку и распаковываются
            $buffer = New-Object System.IO.MemoryStream
            foreach ($f in $files) { $bytes = [System.IO.File]::ReadAllBytes($f.FullName); $buffer.Write($bytes, 0, $bytes.Length) }
            $buffer.Position = 0
            $zip = New-Object System.IO.Compression.GZipStream($buffer, [System.IO.Compression.CompressionMode]::Decompress)
            $out = [System.IO.File]::Create($target)
            try { $zip.CopyTo($out) } finally { $out.Dispose(); $zip.Dispose(); $buffer.Dispose() }
            (Get-Item $target).LastWriteTime = $time
        }
    }
    $memory = Join-Path $src 'memory'
    if (Test-Path $memory) {
        Copy-Item (Join-Path $memory '*') (Join-Path $dest 'memory') -Recurse -Force
    }
    Write-Host "восстановлено в $dest"
}
Write-Host "Готово. Перезапустите VS Code и откройте чат через историю в панели Claude." -ForegroundColor Green
