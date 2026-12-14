Unicode true
RequestExecutionLevel user
ManifestDPIAware true
SetCompressor /SOLID lzma
Name "Энигма"
OutFile "Enigma-Setup.exe"
InstallDir "$LOCALAPPDATA\Programs\Enigma"
BrandingText "Энигма"
VIProductVersion "1.0.0.0"
VIAddVersionKey "ProductName" "Энигма"
VIAddVersionKey "FileDescription" "Установка «Энигмы»"
VIAddVersionKey "FileVersion" "1.0.0"
VIAddVersionKey "LegalCopyright" "Проект «Энигма»"

!include "MUI2.nsh"
!include "x64.nsh"
!define UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\EnigmaSimulator"
!define MUI_ICON "enigma.ico"
!define MUI_UNICON "enigma.ico"
!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TITLE "Установка «Энигмы»"
!define MUI_WELCOMEPAGE_TEXT "Симулятор установится для текущего пользователя в папку $INSTDIR.$\r$\n$\r$\nJava входит в комплект. Перед обновлением закройте запущенную «Энигму»."
!insertmacro MUI_PAGE_WELCOME
!define MUI_COMPONENTSPAGE_NODESC
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\Enigma.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Запустить «Энигму»"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "Russian"

; Check for a running JVM before changing any installed files.
!macro CheckRuntime
    ${If} ${FileExists} "$INSTDIR\runtime\bin\server\jvm.dll"
        System::Call 'kernel32::CreateFileW(w "$INSTDIR\runtime\bin\server\jvm.dll", i 0x40000000, i 0, p 0, i 3, i 0, p 0) p.r0'
        ${If} $0 == -1
            MessageBox MB_ICONSTOP "Закройте «Энигму» и повторите попытку." /SD IDOK
            Abort
        ${EndIf}
        System::Call 'kernel32::CloseHandle(p r0)'
    ${EndIf}
!macroend

Function .onInit
    ${IfNot} ${RunningX64}
        MessageBox MB_ICONSTOP "Для запуска «Энигмы» нужна 64-разрядная Windows." /SD IDOK
        Abort
    ${EndIf}
FunctionEnd

Section "Энигма и встроенная Java" Main
    SectionIn RO
    !insertmacro CheckRuntime
    SetOutPath "$INSTDIR"
    File /r "Enigma\*"
    WriteUninstaller "$INSTDIR\Uninstall.exe"
    CreateShortcut "$SMPROGRAMS\Энигма.lnk" "$INSTDIR\Enigma.exe"
    WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayName" "Энигма"
    WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayIcon" "$INSTDIR\Enigma.exe"
    WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayVersion" "1.0.0"
    WriteRegStr HKCU "${UNINSTALL_KEY}" "InstallLocation" "$INSTDIR"
    WriteRegStr HKCU "${UNINSTALL_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
    WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoModify" 1
    WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoRepair" 1
SectionEnd

Section /o "Ярлык на рабочем столе"
    CreateShortcut "$DESKTOP\Энигма.lnk" "$INSTDIR\Enigma.exe"
    WriteRegDWORD HKCU "${UNINSTALL_KEY}" "DesktopShortcut" 1
SectionEnd

Section "Uninstall"
    !insertmacro CheckRuntime
    !include "remove-files.nsh"
    ReadRegDWORD $0 HKCU "${UNINSTALL_KEY}" "DesktopShortcut"
    ${If} $0 == 1
        Delete "$DESKTOP\Энигма.lnk"
    ${EndIf}
    Delete "$SMPROGRAMS\Энигма.lnk"
    DeleteRegKey HKCU "${UNINSTALL_KEY}"
    Delete "$INSTDIR\Uninstall.exe"
    RMDir "$INSTDIR"
SectionEnd
