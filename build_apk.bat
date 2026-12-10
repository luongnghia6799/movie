@echo off
setlocal EnableDelayedExpansion
chcp 65001 >nul

title Dong Goi APK - AnimeNeko

echo ================================================================
echo           DONG GOI APK - ANIMENEKO (PROJECT ROOT)
echo ================================================================
echo.

REM Chuyen ve thu muc goc chua script
cd /d "%~dp0"

REM 1. Tu dong tim kiem JAVA_HOME
if "%JAVA_HOME%"=="" (
    echo [i] Dang kiem tra JDK / Java...
    if exist "%USERPROFILE%\.jdks\jbr-21*" (
        for /d %%D in ("%USERPROFILE%\.jdks\jbr-21*") do if exist "%%D\bin\java.exe" set "JAVA_HOME=%%D"
    )
    if "!JAVA_HOME!"=="" (
        if exist "C:\Program Files\Java\jdk-21\bin\java.exe" (
            set "JAVA_HOME=C:\Program Files\Java\jdk-21"
        ) else if exist "C:\Program Files\Java\jdk-17\bin\java.exe" (
            set "JAVA_HOME=C:\Program Files\Java\jdk-17"
        ) else if exist "C:\Program Files\Eclipse Adoptium\jdk-17*\bin\java.exe" (
            for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%D"
        ) else if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" (
            set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
        ) else if exist "C:\Program Files\Android\Android Studio\jre\bin\java.exe" (
            set "JAVA_HOME=C:\Program Files\Android\Android Studio\jre"
        )
    )
)

if not "%JAVA_HOME%"=="" (
    echo [OK] JAVA_HOME: %JAVA_HOME%
    set "PATH=%JAVA_HOME%\bin;%PATH%"
) else (
    echo [!] Chua xac dinh JAVA_HOME, thu chay voi Java mac dinh...
)

REM 1.5 Tu dong tim kiem va cau hinh Android SDK
if "%ANDROID_HOME%"=="" (
    if exist "%LOCALAPPDATA%\Android\Sdk" (
        set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
    ) else if exist "C:\Users\%USERNAME%\AppData\Local\Android\Sdk" (
        set "ANDROID_HOME=C:\Users\%USERNAME%\AppData\Local\Android\Sdk"
    ) else if exist "C:\Android\Sdk" (
        set "ANDROID_HOME=C:\Android\Sdk"
    ) else if exist "D:\Android\Sdk" (
        set "ANDROID_HOME=D:\Android\Sdk"
    ) else if exist "E:\Android\Sdk" (
        set "ANDROID_HOME=E:\Android\Sdk"
    )
)

if not "%ANDROID_HOME%"=="" (
    echo [OK] ANDROID_HOME: %ANDROID_HOME%
    set "SDK_ESCAPED=%ANDROID_HOME:\=\\%"
    echo sdk.dir=!SDK_ESCAPED!> "%~dp0android\local.properties"
) else (
    echo [!] CHUA TIM THAY ANDROID SDK TREN MAY.
)

REM 2. Dong bo Web Assets tu www vao Android Assets
echo.
echo ----------------------------------------------------------------
echo [1/3] Dong bo Web Assets...
set "WWW_DIR=%~dp0www"
set "ASSETS_PUBLIC=%~dp0android\app\src\main\assets\public"

if exist "%WWW_DIR%" (
    if not exist "%ASSETS_PUBLIC%" mkdir "%ASSETS_PUBLIC%"
    xcopy "%WWW_DIR%\*" "%ASSETS_PUBLIC%\" /E /Y /Q >nul 2>&1
    echo [OK] Da dong bo web assets tu www vao Android thanh cong!
) else (
    echo [i] Thu muc www khong ton tai, bo qua buoc nay.
)

REM 3. Menu lua chon
echo.
echo ----------------------------------------------------------------
echo CHON CHE DO DONG GOI:
echo   [1] Dong goi RELEASE APK (Khuyen dung - Da ky chu ky so)
echo   [2] Dong goi DEBUG APK
echo   [3] Clean va Build lai tu dau (Clean + Rebuild Release)
echo   [4] Upload APK da build len GitHub Release (luongnghia6799/movie)
echo   [5] Mo thu muc chua file APK da build
echo   [0] Thoat
echo ----------------------------------------------------------------
set /p CHOICE="Nhap lua chon (mac dinh 1): "

if "%CHOICE%"=="" set CHOICE=1
if "%CHOICE%"=="0" goto END_SCRIPT
if "%CHOICE%"=="5" goto OPEN_DIR
if "%CHOICE%"=="4" goto MENU_UPLOAD_RELEASE
if "%CHOICE%"=="2" goto DO_DEBUG
if "%CHOICE%"=="3" goto DO_CLEAN
goto DO_RELEASE

:DO_RELEASE
echo.
echo [2/3] Dang build RELEASE APK...
cd /d "%~dp0android"
call "%~dp0android\gradlew.bat" assembleRelease
if %ERRORLEVEL% NEQ 0 goto BUILD_ERROR
goto COPY_RELEASE_APK

:DO_DEBUG
echo.
echo [2/3] Dang build DEBUG APK...
cd /d "%~dp0android"
call "%~dp0android\gradlew.bat" assembleDebug
if %ERRORLEVEL% NEQ 0 goto BUILD_ERROR
goto COPY_DEBUG_APK

:DO_CLEAN
echo.
echo [2/3] Dang clean va build lai Release APK...
cd /d "%~dp0android"
call "%~dp0android\gradlew.bat" clean assembleRelease
if %ERRORLEVEL% NEQ 0 goto BUILD_ERROR
goto COPY_RELEASE_APK

:COPY_RELEASE_APK
set "SRC_APK=%~dp0android\app\build\outputs\apk\release\app-release.apk"
set "DEST_DIR=%~dp0release"
if not exist "%DEST_DIR%" mkdir "%DEST_DIR%"
set "DEST_APK=%DEST_DIR%\AnimeNeko-release.apk"

if exist "%SRC_APK%" (
    copy /y "%SRC_APK%" "%DEST_APK%" >nul
    copy /y "%SRC_APK%" "%DEST_DIR%\app-release.apk" >nul
    echo.
    echo ================================================================
    echo           DONG GOI RELEASE APK THANH CONG!
    echo ================================================================
    echo [OK] File APK da duoc tao tai:
    echo      - %DEST_APK%
    echo      - %DEST_DIR%\app-release.apk
    echo.
    
    for %%F in ("%DEST_APK%") do (
        set /a SIZE_MB=%%~zF/1048576
        echo [*] Dung luong file: %%~zF bytes - khoang !SIZE_MB! MB
    )
    
    echo.
    set /p UPLOAD_NOW="Ban co muon upload APK len GitHub Release (luongnghia6799/movie) khong? [Y/N, mac dinh N]: "
    if /i "!UPLOAD_NOW!"=="Y" (
        call :DO_UPLOAD_GITHUB
    )

    echo.
    set /p OPEN_NOW="Ban co muon mo thu muc chua file APK khong? [Y/N, mac dinh Y]: "
    if "!OPEN_NOW!"=="" set OPEN_NOW=Y
    if /i "!OPEN_NOW!"=="Y" (
        explorer /select,"%DEST_APK%"
    )
) else (
    echo [!] Khong tim thay file APK sau khi build xong.
)
goto END_SCRIPT

:COPY_DEBUG_APK
set "SRC_APK=%~dp0android\app\build\outputs\apk\debug\app-debug.apk"
set "DEST_DIR=%~dp0release"
if not exist "%DEST_DIR%" mkdir "%DEST_DIR%"
set "DEST_APK=%DEST_DIR%\AnimeNeko-debug.apk"

if exist "%SRC_APK%" (
    copy /y "%SRC_APK%" "%DEST_APK%" >nul
    echo.
    echo ================================================================
    echo           DONG GOI DEBUG APK THANH CONG!
    echo ================================================================
    echo [OK] File APK da duoc tao tai:
    echo      %DEST_APK%
    echo.
    explorer /select,"%DEST_APK%"
) else (
    echo [!] Khong tim thay file APK debug.
)
goto END_SCRIPT

:MENU_UPLOAD_RELEASE
call :DO_UPLOAD_GITHUB
goto END_SCRIPT

:DO_UPLOAD_GITHUB
echo.
echo ================================================================
echo       UPLOAD APK LEN GITHUB RELEASE (luongnghia6799/movie)
echo ================================================================
set "REPO=luongnghia6799/movie"
set "UPLOAD_TARGET_APK=%~dp0release\AnimeNeko-release.apk"

if not exist "!UPLOAD_TARGET_APK!" (
    if exist "%~dp0android\app\build\outputs\apk\release\app-release.apk" (
        set "UPLOAD_TARGET_APK=%~dp0android\app\build\outputs\apk\release\app-release.apk"
    ) else (
        echo [!] Khong tim thay file APK Release de upload. Vui long build APK truoc!
        exit /b 1
    )
)

where gh >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [!] GitHub CLI chua duoc cai dat.
    echo     Vui long cai dat tu: https://cli.github.com/
    exit /b 1
)

REM Lay version tu build.gradle
set "DETECTED_VER=1.0.0"
if exist "%~dp0android\app\build.gradle" (
    for /f "tokens=2 delims= " %%v in ('findstr /r /c:"versionName " "%~dp0android\app\build.gradle"') do (
        set "RAW_VER=%%~v"
        if not "!RAW_VER!"=="" set "DETECTED_VER=!RAW_VER!"
    )
)

echo [*] Phien ban tim thay: v!DETECTED_VER!
set /p REL_TAG="Nhap Tag version cho Release [mac dinh v!DETECTED_VER!]: "
if "!REL_TAG!"=="" set "REL_TAG=v!DETECTED_VER!"

set /p REL_TITLE="Nhap Tieu de Release [mac dinh AnimeNeko !REL_TAG!]: "
if "!REL_TITLE!"=="" set "REL_TITLE=AnimeNeko !REL_TAG!"

set /p REL_NOTES="Nhap Ghi chu phat hanh [mac dinh: Phien ban AnimeNeko !REL_TAG!]: "
if "!REL_NOTES!"=="" set "REL_NOTES=Phien ban AnimeNeko !REL_TAG!"

echo.
echo [i] Dang upload len GitHub: %REPO% ...
echo     Tag: !REL_TAG!
echo     Title: !REL_TITLE!
echo     File APK: !UPLOAD_TARGET_APK!
echo.

gh release view "!REL_TAG!" --repo %REPO% >nul 2>&1
if %ERRORLEVEL% EQU 0 (
    echo [i] Release !REL_TAG! da ton tai tren GitHub, dang upload ghi de file APK...
    gh release upload "!REL_TAG!" "!UPLOAD_TARGET_APK!" --repo %REPO% --clobber
) else (
    echo [i] Dang tao Release moi !REL_TAG! va upload APK...
    gh release create "!REL_TAG!" "!UPLOAD_TARGET_APK!" --repo %REPO% --title "!REL_TITLE!" --notes "!REL_NOTES!"
)

if %ERRORLEVEL% EQU 0 (
    echo.
    echo ================================================================
    echo           UPLOAD GITHUB RELEASE THANH CONG!
    echo ================================================================
    echo [OK] Link Release: https://github.com/%REPO%/releases/tag/!REL_TAG!
) else (
    echo.
    echo [!] Upload that bai! Vui long kiem tra lai ket noi hoac quyen GitHub CLI.
)
exit /b 0

:OPEN_DIR
set "DEST_DIR=%~dp0release"
if exist "%DEST_DIR%" (
    explorer "%DEST_DIR%"
) else (
    explorer "%~dp0android\app\build\outputs\apk"
)
goto END_SCRIPT

:BUILD_ERROR
echo.
echo ================================================================
echo           LOI: DONG GOI APK THAT BAI!
echo ================================================================
echo Vui long kiem tra lai thong bao loi cua Gradle o tren.
echo.
pause
exit /b 1

:END_SCRIPT
echo.
pause
