@echo off
rem Builds Meowgard from this source on Windows. Needs Java 25 (java -version). Jars end up in out\ with their SHA-256.
cd /d "%~dp0"
if not exist out mkdir out
for %%v in (26.2 26.3) do (
  pushd %%v
  call gradlew.bat build --no-daemon || (popd & exit /b 1)
  popd
  for %%f in (%%v\build\libs\*.jar) do echo %%f | findstr /v /c:"-sources" >nul && copy /y "%%f" out\ >nul
)
for %%f in (out\*.jar) do certutil -hashfile "%%f" SHA256
pause
