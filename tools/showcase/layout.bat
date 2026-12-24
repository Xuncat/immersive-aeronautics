@echo off
setlocal
pushd "%~dp0..\.." || exit /b 1
if not exist "run\client\saves\IA-Workshop-Layout-Fix\level.dat" (
    echo Missing save. See tools\showcase\README.md for -PworkshopPreview.
    popd
    pause
    exit /b 1
)
call gradlew.bat runClient -Pwith_jei -Procket_fixture_world=IA-Workshop-Layout-Fix --offline --console=plain
set "result=%errorlevel%"
popd
if not "%result%"=="0" pause
exit /b %result%
