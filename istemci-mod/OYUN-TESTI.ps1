# KCZ Client OYUN TESTI (gelistirici): .\OYUN-TESTI.ps1 <surum> <fabric-api> [senaryo] [dunya]
# Ornek: .\OYUN-TESTI.ps1 26.3 0.161.0+26.3 esc,hud,menu kcztest   (dunya: run\<surum>\saves icinde; bos = yeni dunya olusturur)
# Senaryolar: esc (Esc kamerasi), hud (HUD duzenleyici), menu (KCZ Menu). Ekran goruntuleri run\<surum>\screenshots.
# Kullanicinin KCZ ayari kopyalanir; asil oyun klasorune dokunulmaz. run\ depoya girmez (.gitignore).
param([string]$mc, [string]$fapi, [string]$senaryo = 'esc,hud,menu', [string]$dunya = 'kcztest')
# KCZ Client oyun testi: geliştirici oyununu dünyayla açar, senaryo kendi oynar ve ekran görüntüsü alır.
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = (Get-ChildItem "$env:ProgramFiles\Eclipse Adoptium" -Directory | Where-Object Name -match '^jdk-?2[5-9]' | Sort-Object Name -Descending | Select-Object -First 1).FullName }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
Set-Location $PSScriptRoot
Remove-Item "run\$mc\screenshots" -Recurse -ErrorAction SilentlyContinue
Remove-Item "run\$mc\logs\latest.log" -ErrorAction SilentlyContinue
# Test ayarları: odak kaybında duraklatma yok, Türkçe, öğretici kapalı; KCZ ayarı kullanıcınınkinin kopyası (Esc kamerası 360)
New-Item -ItemType Directory -Force "run\$mc\config" | Out-Null
$op = "run\$mc\options.txt"
$sat = @('pauseOnLostFocus:false', 'lang:tr_tr', 'tutorialStep:none', 'onboardAccessibility:false')
if (Test-Path $op) { $eski = Get-Content $op -Encoding UTF8 | Where-Object { $_ -notmatch '^(pauseOnLostFocus|lang|tutorialStep|onboardAccessibility):' }; $sat = $eski + $sat }
[IO.File]::WriteAllLines((Join-Path (Get-Location) $op), [string[]]$sat)
$kayit = Join-Path $env:APPDATA ("K" + [char]0xC7 + "Z Launcher\oyun-verileri\minecraft\config\kcz-client.json")
$kj = Get-Content $kayit -Raw -Encoding UTF8 | ConvertFrom-Json
# Ayar degistirmek icin: $env:KCZ_TEST_AYAR = 'escUzaklik=uzak;escKamera=salinan'
if ($env:KCZ_TEST_AYAR) { foreach ($p in $env:KCZ_TEST_AYAR.Split(';')) { $a, $v = $p.Split('=', 2); if ($v -eq 'true') { $v = $true } elseif ($v -eq 'false') { $v = $false }; $kj | Add-Member -NotePropertyName $a -NotePropertyValue $v -Force } }
[IO.File]::WriteAllText((Join-Path (Get-Location) "run\$mc\config\kcz-client.json"), ($kj | ConvertTo-Json -Depth 10), (New-Object Text.UTF8Encoding($false)))
$ek = @()
# dunya "sunucu:<adres>" ise tek oyunculu dünya yerine o sunucuya bağlanır (PAKET-TESTI.ps1)
if ($dunya -like 'sunucu:*') { $ek += "-Psunucu=$($dunya.Substring(7))" } elseif ($dunya) { $ek += "-Pdunya=$dunya" }
$c = .\gradlew.bat runClient --no-daemon "-Pmc=$mc" "-Pfapi=$fapi" "-PoyunTesti=$senaryo" @ek 2>&1 | ForEach-Object { "$_" }
New-Item -ItemType Directory -Force "run\$mc" | Out-Null; [IO.File]::WriteAllLines((Join-Path $PSScriptRoot "run\$mc\test-cikti.txt"), [string[]]$c)
$c | Select-String 'BUILD|error:' | Select-Object -First 6 | ForEach-Object { $_.Line }
$h = $c | Select-String 'error:' | Select-Object -First 3
foreach ($x in $h) { $i = [array]::IndexOf($c, $x.Line); if ($i -ge 0) { $c[$i..($i + 3)] } }
if (Test-Path "run\$mc\logs\latest.log") {
  Get-Content "run\$mc\logs\latest.log" -Encoding UTF8 | Select-String 'KCZ TEST|ERROR|Exception|mixin' | Select-Object -First 40 | ForEach-Object { $_.Line.Substring(0, [Math]::Min(260, $_.Line.Length)) }
}
Get-ChildItem "run\$mc\screenshots" -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
