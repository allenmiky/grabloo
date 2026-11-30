Unicode True
RequestExecutionLevel user
SetCompressor /SOLID lzma
!include "LogicLib.nsh"
!include "MUI2.nsh"


!define APP_PUBLISHER "{{ app_publisher }}"
!define APP_NAME "{{ app_name }}"
!define APP_DISPLAY_NAME "{{ app_display_name }}"
!define APP_DATA_DIR_NAME "{{ app_data_dir_name }}"
!define APP_VERSION "{{ app_version }}"
!define APP_VERSION_WITH_BUILD "{{ app_version_with_build }}"
!define APP_DISPLAY_VERSION "{{ app_display_version }}"
!define SOURCE_CODE_URL "{{ source_code_url }}"
!define PROJECT_WEBSITE "{{ project_website }}"
!define COPYRIGHT "{{ copyright }}"

!define INPUT_DIR "{{ input_dir }}"
!define LICENSE_FILE "{{ license_file }}"
!define MAIN_BINARY_NAME "${APP_NAME}"
!define NATIVE_MESSAGING_HOST_BINARY_NAME "{{ native_messaging_host_binary_name }}"
!define CLI_BINARY_NAME "{{ cli_binary_name }}"

!define SIDEBAR_IMAGE "{{ sidebar_image_file }}"
!define HEADER_IMAGE "{{ header_image_file }}"
!define ICON_FILE "{{ icon_file }}"

!define REG_UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}"
!define REG_RUN_KEY "Software\Microsoft\Windows\CurrentVersion\Run\${APP_NAME}"
!define REG_APP_KEY "Software\${APP_NAME}"

; icon for this installer!

Icon "${ICON_FILE}"
!define MUI_ICON "${ICON_FILE}"
!define MUI_UNICON "${ICON_FILE}"

!if "${SIDEBAR_IMAGE}" != ""
  !define MUI_WELCOMEFINISHPAGE_BITMAP "${SIDEBAR_IMAGE}"
  !define MUI_WELCOMEFINISHPAGE_BITMAP_NOSTRETCH

  !define MUI_UNWELCOMEFINISHPAGE_BITMAP "${SIDEBAR_IMAGE}"
  !define MUI_UNWELCOMEFINISHPAGE_BITMAP_NOSTRETCH
!endif

!if "${HEADER_IMAGE}" != ""
  !define MUI_HEADERIMAGE
  !define MUI_HEADERIMAGE_RIGHT
  !define MUI_HEADERIMAGE_BITMAP "${HEADER_IMAGE}"
  !define MUI_HEADERIMAGE_BITMAP_NOSTRETCH

  !define MUI_UNHEADERIMAGE
  !define MUI_UNHEADERIMAGE_BITMAP "${HEADER_IMAGE}"
  !define MUI_UNHEADERIMAGE_BITMAP_NOSTRETCH
!endif

VIProductVersion "${APP_VERSION_WITH_BUILD}"
VIAddVersionKey "ProductName" "${APP_DISPLAY_NAME}"
VIAddVersionKey "FileDescription" "${APP_DISPLAY_NAME}"
VIAddVersionKey "LegalCopyright" "${COPYRIGHT}"
VIAddVersionKey "FileVersion" "${APP_VERSION_WITH_BUILD}"
VIAddVersionKey "ProductVersion" "${APP_VERSION_WITH_BUILD}"

Name "${APP_DISPLAY_NAME}"
OutFile "{{ output_file }}"

InstallDir "$LOCALAPPDATA\${APP_NAME}"


!define INSTALL_DIR `$INSTDIR`
Function .onInit

    ; Call RestorePreviousInstallLocation

FunctionEnd

; MUI2 Customizations for Mojave Dark Theme
!define MUI_BGCOLOR "222429"
!define MUI_CUSTOMFUNCTION_GUIINIT DarkThemeGUIInit
!define MUI_CUSTOMFUNCTION_UNGUIINIT un.DarkThemeGUIInit

!define MUI_WELCOMEPAGE_TITLE "Welcome to ${APP_DISPLAY_NAME} Setup"
!define MUI_WELCOMEPAGE_TEXT "This will install ${APP_DISPLAY_NAME} ${APP_DISPLAY_VERSION} on your computer.$\n$\nClick Next to continue."

!define MUI_FINISHPAGE_TITLE "Completing ${APP_DISPLAY_NAME} Setup"
!define MUI_FINISHPAGE_TEXT "Click Finish to close this wizard and launch ${APP_DISPLAY_NAME}."

!define MUI_LICENSEPAGE_TEXT_TOP "Please review the license agreement before installing ${APP_DISPLAY_NAME}."
!define MUI_LICENSEPAGE_TEXT_BOTTOM "If you accept the terms of the agreement, click I Agree to continue. You must accept the agreement to install ${APP_DISPLAY_NAME}."

!define MUI_COMPONENTSPAGE_TEXT_TOP "Select the features you want to install."
!define MUI_COMPONENTSPAGE_TEXT_DESCRIPTION_INFO "Move your mouse over a component to see its description."

!define MUI_INSTFILESPAGE_TEXT "Extracting files..."

!define MUI_TEXT_INSTALLING_TITLE "Installing ${APP_DISPLAY_NAME}"
!define MUI_TEXT_FINISH_TITLE "Setup Complete"
!define MUI_TEXT_FINISH_SUBTITLE "Click Finish to exit setup."

!define MUI_FINISHPAGE_NOAUTOCLOSE
!define MUI_INSTFILESPAGE_NOAUTOCLOSE

; configure finish page
!if "${SOURCE_CODE_URL}" != ""
!define MUI_FINISHPAGE_LINK "Visit Grabbo Website"
!define MUI_FINISHPAGE_LINK_LOCATION "${SOURCE_CODE_URL}"
!endif
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_FUNCTION RunMainBinary
!define MUI_FINISHPAGE_RUN_TEXT "Launch ${APP_DISPLAY_NAME}"
!define MUI_FINISHPAGE_RUN_NOTCHECKED "Launch ${APP_DISPLAY_NAME}"

;Installation Pages
!define MUI_PAGE_CUSTOMFUNCTION_SHOW WelcomeShow
!insertmacro MUI_PAGE_WELCOME
!define MUI_PAGE_CUSTOMFUNCTION_SHOW LicenseShow
!insertmacro MUI_PAGE_LICENSE "${LICENSE_FILE}"
!define MUI_PAGE_CUSTOMFUNCTION_SHOW ComponentsShow
!insertmacro MUI_PAGE_COMPONENTS
!define MUI_PAGE_CUSTOMFUNCTION_SHOW InnerPageDarkShow
!insertmacro MUI_PAGE_INSTFILES
!define MUI_PAGE_CUSTOMFUNCTION_SHOW FinishShow
!insertmacro MUI_PAGE_FINISH

;Uninstallation Pages
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.WelcomeShow
!insertmacro MUI_UNPAGE_WELCOME
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.ComponentsShow
!insertmacro MUI_UNPAGE_COMPONENTS
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.InnerPageDarkShow
!insertmacro MUI_UNPAGE_CONFIRM
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.InnerPageDarkShow
!insertmacro MUI_UNPAGE_INSTFILES
!define MUI_PAGE_CUSTOMFUNCTION_SHOW un.FinishShow
!insertmacro MUI_UNPAGE_FINISH

; set language
!insertmacro MUI_LANGUAGE "English"

; Mojave Dark Theme Helpers
!macro ApplyDarkHeaderAndFrame
    SetCtlColors $HWNDPARENT 0xE2E8F0 0x1C1E22
    GetDlgItem $0 $HWNDPARENT 1034
    SetCtlColors $0 0xF8FAFC 0x202228
    GetDlgItem $0 $HWNDPARENT 1037
    SetCtlColors $0 0xF8FAFC 0x202228
    GetDlgItem $0 $HWNDPARENT 1038
    SetCtlColors $0 0x94A3B8 0x202228
    GetDlgItem $0 $HWNDPARENT 1028
    SetCtlColors $0 0x64748B 0x1C1E22
!macroend

Function DarkThemeGUIInit
    !insertmacro ApplyDarkHeaderAndFrame
FunctionEnd

Function un.DarkThemeGUIInit
    !insertmacro ApplyDarkHeaderAndFrame
FunctionEnd

Function WelcomeShow
    SetCtlColors $mui.WelcomePage 0xE2E8F0 0x222429
    SetCtlColors $mui.WelcomePage.Title 0xF8FAFC 0x222429
    SetCtlColors $mui.WelcomePage.Text 0xCBD5E1 0x222429
FunctionEnd

Function un.WelcomeShow
    SetCtlColors $mui.WelcomePage 0xE2E8F0 0x222429
    SetCtlColors $mui.WelcomePage.Title 0xF8FAFC 0x222429
    SetCtlColors $mui.WelcomePage.Text 0xCBD5E1 0x222429
FunctionEnd

Function FinishShow
    SetCtlColors $mui.FinishPage 0xE2E8F0 0x222429
    SetCtlColors $mui.FinishPage.Title 0xF8FAFC 0x222429
    SetCtlColors $mui.FinishPage.Text 0xCBD5E1 0x222429
    SetCtlColors $mui.FinishPage.Run 0xE2E8F0 0x222429
FunctionEnd

Function un.FinishShow
    SetCtlColors $mui.FinishPage 0xE2E8F0 0x222429
    SetCtlColors $mui.FinishPage.Title 0xF8FAFC 0x222429
    SetCtlColors $mui.FinishPage.Text 0xCBD5E1 0x222429
FunctionEnd

Function InnerPageDarkShow
    FindWindow $0 "#32770" "" $HWNDPARENT
    SetCtlColors $0 0xE2E8F0 0x222429
FunctionEnd

Function un.InnerPageDarkShow
    FindWindow $0 "#32770" "" $HWNDPARENT
    SetCtlColors $0 0xE2E8F0 0x222429
FunctionEnd

Function LicenseShow
    FindWindow $0 "#32770" "" $HWNDPARENT
    SetCtlColors $0 0xE2E8F0 0x222429
    GetDlgItem $1 $0 1000
    SendMessage $1 1091 0 0x221D1B
FunctionEnd

Function ComponentsShow
    FindWindow $0 "#32770" "" $HWNDPARENT
    SetCtlColors $0 0xE2E8F0 0x222429
    GetDlgItem $1 $0 1032
    SendMessage $1 4381 0 0x221D1B
    SendMessage $1 4382 0 0xF9F5F1
FunctionEnd

Function un.ComponentsShow
    FindWindow $0 "#32770" "" $HWNDPARENT
    SetCtlColors $0 0xE2E8F0 0x222429
    GetDlgItem $1 $0 1032
    SendMessage $1 4381 0 0x221D1B
    SendMessage $1 4382 0 0xF9F5F1
FunctionEnd

; a macro clear files to cleanup installation folder
!macro clearFiles
    RmDir /r "${INSTALL_DIR}\app"
    RmDir /r "${INSTALL_DIR}\runtime"
    Delete "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
    Delete "${INSTALL_DIR}\${MAIN_BINARY_NAME}.ico"
    Delete "${INSTALL_DIR}\${CLI_BINARY_NAME}.exe"
    Delete "${INSTALL_DIR}\${NATIVE_MESSAGING_HOST_BINARY_NAME}.exe"
    Delete "${INSTALL_DIR}\uninstall.exe"
    RmDir "${INSTALL_DIR}"
!macroend

Function RunMainBinary
   Exec "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
FunctionEnd

!macro closeProcess executableName
    DetailPrint "Stopping Executable ${executableName}"

    ${If} "$EXEFILE" != "${executableName}"
        ExecWait 'taskkill /F /IM "${executableName}"' $0
    ${Else}
        DetailPrint "It seems that installer file name is same as executable name"
        DetailPrint "Please close app manually"
        StrCpy $0 "1"
    ${Endif}
!macroend

; Function RestorePreviousInstallLocation
;     ReadRegStr $4 SHCTX "${REG_APP_KEY}" "InstallPath"
;     ${if} $4 != ""
;         StrCpy $INSTDIR $4
;     ${endif}
; FunctionEnd

; I should improve this.
!macro closeApp
    !insertmacro closeProcess "${NATIVE_MESSAGING_HOST_BINARY_NAME}.exe"
    !insertmacro closeProcess "${CLI_BINARY_NAME}.exe"
    !insertmacro closeProcess "${MAIN_BINARY_NAME}.exe"

    ${If} $0 == "0"
        Sleep 500
        BringToFront ; when we sleep it seems that window goes down
        DetailPrint "Current app stopped successfully"
    ${Endif}
!macroend

!macro CreateStartMenu
	createDirectory "$SMPROGRAMS\${APP_DISPLAY_NAME}"
	createShortCut "$SMPROGRAMS\${APP_DISPLAY_NAME}\${APP_DISPLAY_NAME}.lnk" "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
!macroend

!macro RemoveStartMenu
	RmDir /r "$SMPROGRAMS\${APP_DISPLAY_NAME}"
!macroend

!macro RemoveUserData
	RMDir /r "$PROFILE\${APP_DATA_DIR_NAME}"
	RmDir /r "${INSTALL_DIR}\${APP_DATA_DIR_NAME}"
!macroend

!macro CreateDesktopShortcut
    CreateShortcut "$DESKTOP\${APP_DISPLAY_NAME}.lnk" "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
!macroend

!macro RemoveDesktopShortCut
	Delete "$DESKTOP\${APP_DISPLAY_NAME}.lnk"
!macroend

Function .onInstSuccess
    ; Check if the installer is running in silent mode
    ${If} ${Silent}
        ; In silent mode, always run the app
        Call RunMainBinary
    ${Endif}
FunctionEnd

Section "${APP_DISPLAY_NAME}"
    SectionInstType RO

    DetailPrint "Closing app (if any)"
    !insertmacro closeApp
    DetailPrint "clearing old app (if any)"
    !insertmacro clearFiles
    DetailPrint "writing new data"
    SetOutPath "${INSTALL_DIR}"
    CreateDirectory "${INSTALL_DIR}"

    WriteUninstaller "${INSTALL_DIR}\uninstall.exe"

    File /nonfatal /r "${INPUT_DIR}\"


    ; Registry information for add/remove programs
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayName" "${APP_DISPLAY_NAME}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayIcon" "$\"${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe$\""
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayVersion" "${APP_VERSION}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "Publisher" "${APP_PUBLISHER}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "InstallLocation" "$\"${INSTALL_DIR}$\""
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "UninstallString" "$\"${INSTALL_DIR}\uninstall.exe$\""
    WriteRegDWORD SHCTX "${REG_UNINSTALL_KEY}" "NoModify" "1"
    WriteRegDWORD SHCTX "${REG_UNINSTALL_KEY}" "NoRepair" "1"

    ; Registry keys for app installation path and version
    WriteRegStr SHCTX "${REG_APP_KEY}" "InstallPath" "${INSTALL_DIR}"
    WriteRegStr SHCTX "${REG_APP_KEY}" "Version" "${APP_VERSION}"
SectionEnd

Section "Start Menu"
    !insertmacro CreateStartMenu
SectionEnd

Section "Desktop Shortcut"
    !insertmacro CreateDesktopShortcut
SectionEnd

Section /o "un.Remove User Data"
    !insertmacro RemoveUserData
SectionEnd

Section "Uninstall"
    SectionInstType RO

    !insertmacro closeApp
    !insertmacro clearFiles

    !insertmacro RemoveStartMenu
    !insertmacro RemoveDesktopShortCut

    DeleteRegKey SHCTX "${REG_UNINSTALL_KEY}"
    DeleteRegKey SHCTX "${REG_APP_KEY}"

    ; remove auto start on boot registry
    DeleteRegValue SHCTX "${REG_RUN_KEY}" "${APP_NAME}"
SectionEnd