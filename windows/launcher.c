#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <strsafe.h>
#include <wchar.h>

static int fail(const wchar_t *message) {
    MessageBoxW(NULL, message, L"Энигма", MB_OK | MB_ICONERROR);
    return 1;
}

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR args, int show) {
    static wchar_t folder[32768], java[32768], jar[32768], command[32768];
    DWORD length = GetModuleFileNameW(NULL, folder, ARRAYSIZE(folder));
    if (!length || length >= ARRAYSIZE(folder) || !wcsrchr(folder, L'\\'))
        return fail(L"Не удалось определить папку приложения.");
    *wcsrchr(folder, L'\\') = L'\0';

    if (FAILED(StringCchPrintfW(java, ARRAYSIZE(java), L"%ls\\runtime\\bin\\javaw.exe", folder)) ||
        FAILED(StringCchPrintfW(jar, ARRAYSIZE(jar), L"%ls\\Enigma.jar", folder)) ||
        FAILED(StringCchPrintfW(command, ARRAYSIZE(command), L"\"%ls\" -jar \"%ls\"", java, jar)))
        return fail(L"Слишком длинный путь. Переместите папку «Энигма» ближе к корню диска.");

    if (GetFileAttributesW(java) == INVALID_FILE_ATTRIBUTES ||
        GetFileAttributesW(jar) == INVALID_FILE_ATTRIBUTES)
        return fail(L"Рядом с Enigma.exe нужны Enigma.jar и папка runtime.\n"
                    L"Распакуйте архив целиком или повторите установку.");

    STARTUPINFOW startup = { .cb = sizeof(STARTUPINFOW) };
    PROCESS_INFORMATION process;
    if (!CreateProcessW(java, command, NULL, NULL, FALSE, CREATE_NO_WINDOW,
                        NULL, folder, &startup, &process))
        return fail(L"Не удалось запустить встроенную Java. Повторите установку «Энигмы».");
    CloseHandle(process.hThread);
    CloseHandle(process.hProcess);
    return 0;
}
