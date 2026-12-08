# KCZ Client: hesap gecisinde sunucu doku paketi testi (gelistirici). Ornek: .\PAKET-TESTI.ps1 26.3 0.161.0+26.3
# Yerel bir Minecraft sunucusu acar (loom onbellegindeki resmi sunucu jar'i; online-mode kapali, sadece 127.0.0.1),
# zorunlu test paketini 127.0.0.1:25600'den verir, OYUN-TESTI'yi "paket" senaryosuyla bu sunucuya baglar, sonunda
# sunucuyu ve paket sunucusunu kapatir. Her sey run\<surum>-sunucu ve run\<surum>-paket icinde (depoya girmez).
param([string]$mc, [string]$fapi)
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = (Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium" -Directory | Where-Object Name -match '^jdk-?2[5-9]' | Sort-Object Name -Descending | Select-Object -First 1).FullName }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
Set-Location $PSScriptRoot
$sunucuJar = "$env:USERPROFILE\.gradle\caches\fabric-loom\$mc\minecraft-server.jar"
if (-not (Test-Path $sunucuJar)) { "Sunucu jar'i yok: $sunucuJar (once DERLE.ps1)"; exit 1 }
$sd = Join-Path $PSScriptRoot "run\$mc-sunucu"
$pd = Join-Path $PSScriptRoot "run\$mc-paket"
New-Item -ItemType Directory -Force $sd, $pd | Out-Null

# Test paketi: cimen ustu dama desenli (fotografta paketin durdugu gorunsun)
Add-Type -AssemblyName System.Drawing, System.IO.Compression
$bmp = New-Object System.Drawing.Bitmap 16, 16
for ($x = 0; $x -lt 16; $x++) { for ($y = 0; $y -lt 16; $y++) {
  $c = if ((([math]::Floor($x / 4)) + ([math]::Floor($y / 4))) % 2 -eq 0) { [System.Drawing.Color]::White } else { [System.Drawing.Color]::FromArgb(40, 40, 40) }
  $bmp.SetPixel($x, $y, $c) } }
$png = New-Object IO.MemoryStream; $bmp.Save($png, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
$zipYol = Join-Path $pd 'kcz-test-paket.zip'
Remove-Item $zipYol -ErrorAction SilentlyContinue
$fs = [IO.File]::Open($zipYol, 'Create')
$zip = New-Object IO.Compression.ZipArchive($fs, [IO.Compression.ZipArchiveMode]::Create)
$g = $zip.CreateEntry('pack.mcmeta'); $w = New-Object IO.StreamWriter($g.Open()); $w.Write('{"pack":{"description":"KCZ paket testi","min_format":88,"max_format":97}}'); $w.Close()
$g = $zip.CreateEntry('assets/minecraft/textures/block/grass_block_top.png'); $s = $g.Open(); $png.WriteTo($s); $s.Close()
$zip.Dispose(); $fs.Close()
$sha1 = (Get-FileHash $zipYol -Algorithm SHA1).Hash.ToLower()
$paketId = '6b637a00-7465-4573-b400-706161657401'

# Sunucu ayarlari (her calismada yeniden yazilir)
[IO.File]::WriteAllText("$sd\eula.txt", "eula=true`n")
$ozellik = @(
  'online-mode=false', 'enforce-secure-profile=false', 'white-list=false', 'server-ip=127.0.0.1', 'server-port=25599',
  'level-type=minecraft\:flat', 'level-name=kcz-paket-test', 'generate-structures=false', 'spawn-protection=0',
  'view-distance=4', 'simulation-distance=4', 'max-players=4', 'gamemode=creative', 'motd=KCZ paket testi',
  'resource-pack=http\://127.0.0.1\:25600/kcz-test-paket.zip', "resource-pack-sha1=$sha1", "resource-pack-id=$paketId",
  'require-resource-pack=true', 'sync-chunk-writes=false'
)
[IO.File]::WriteAllLines("$sd\server.properties", [string[]]$ozellik)
Remove-Item "$sd\logs\latest.log" -ErrorAction SilentlyContinue

$sunucu = $null; $http = $null
try {
  $http = Start-Process python -ArgumentList '-m', 'http.server', '25600', '--bind', '127.0.0.1', '--directory', "`"$pd`"" -PassThru -WindowStyle Hidden
  $sunucu = Start-Process "$env:JAVA_HOME\bin\java.exe" -ArgumentList '-Xmx1G', '-jar', "`"$sunucuJar`"", '--nogui' -WorkingDirectory $sd -PassThru -WindowStyle Hidden `
    -RedirectStandardOutput "$sd\cikti.txt" -RedirectStandardError "$sd\hata.txt"
  $hazir = $false
  for ($i = 0; $i -lt 180; $i++) {
    Start-Sleep -Seconds 1
    if ($sunucu.HasExited) { break }
    if ((Test-Path "$sd\logs\latest.log") -and (Select-String -Path "$sd\logs\latest.log" -Pattern 'Done \(' -Quiet)) { $hazir = $true; break }
  }
  if (-not $hazir) { "Sunucu acilamadi:"; Get-Content "$sd\cikti.txt", "$sd\hata.txt" -Tail 15 -ErrorAction SilentlyContinue; exit 1 }
  "Sunucu hazir ($i sn), paket sha1 $sha1"
  .\OYUN-TESTI.ps1 $mc $fapi paket "sunucu:127.0.0.1:25599" | Out-Null
} finally {
  if ($sunucu -and -not $sunucu.HasExited) { Stop-Process -Id $sunucu.Id -Force }
  if ($http -and -not $http.HasExited) { Stop-Process -Id $http.Id -Force }
}

$kayit = "run\$mc\logs\latest.log"
if (Test-Path $kayit) {
  Get-Content $kayit -Encoding UTF8 | Select-String 'KCZ TEST: |Hesap ge.i.i:|ERROR|Exception' |
    Where-Object { $_.Line -notmatch 'ekran de.i.ti|Camera mixin|senaryo paket|authlib|Realms|SignedJWT|user properties|profile key|certificates|attributes|HTTP_ERROR' } |
    ForEach-Object { $_.Line.Substring(0, [Math]::Min(260, $_.Line.Length)) }
}
"Sunucu kaydi (giris/cikis):"
Get-Content "$sd\logs\latest.log" -ErrorAction SilentlyContinue | Select-String 'joined the game|left the game|lost connection|resource pack|kicked' | ForEach-Object { $_.Line }
Get-ChildItem "run\$mc\screenshots" -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
