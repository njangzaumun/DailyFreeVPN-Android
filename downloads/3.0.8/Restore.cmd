@echo off
setlocal
cd /d "%~dp0"
set "APPFILE=DailyFreeVPN-Universal.apk"
set "DIGEST=8a649d98d482c713673400800eb9064357894391e2312dc4272198d09e708d5f"
powershell.exe -NoProfile -NonInteractive -Command "$ErrorActionPreference='Stop';$file=Join-Path $PWD $env:APPFILE; if (!(Test-Path -LiteralPath $file)) { $tmp=Join-Path $PWD ([guid]::NewGuid().ToString()); try { $stream=[IO.File]::Open($tmp,[IO.FileMode]::CreateNew); try { foreach($n in 1..7) { $b=[IO.File]::ReadAllBytes((Join-Path $PWD ('Parts/'+$env:APPFILE+'.'+$n.ToString('000')))); $stream.Write($b,0,$b.Length) } } finally { $stream.Dispose() }; if ((Get-FileHash -LiteralPath $tmp -Algorithm SHA256).Hash -ne $env:DIGEST) { throw 'Incomplete download' }; [IO.File]::Move($tmp,$file) } finally { if (Test-Path -LiteralPath $tmp) { [IO.File]::Delete($tmp) } } }; if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $env:DIGEST) { throw 'Existing file differs. Kept unchanged.' }; Write-Host Verified $file"
if errorlevel 1 (
 echo APK verification failed.
 pause
 exit /b 1
)
pause
