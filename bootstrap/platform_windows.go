package main

import (
	"errors"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"syscall"
	"unsafe"
)

func steamRoots() []string {
	var roots []string
	system := filepath.Join(os.Getenv("SystemRoot"), "System32", "reg.exe")
	query := exec.Command(system, "query", `HKCU\Software\Valve\Steam`, "/v", "SteamPath")
	query.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	if data, err := query.Output(); err == nil {
		for _, line := range strings.Split(string(data), "\n") {
			if _, dir, ok := strings.Cut(line, "REG_SZ"); ok {
				roots = append(roots, strings.TrimSpace(dir))
			}
		}
	}
	for _, key := range []string{"ProgramFiles(x86)", "ProgramFiles"} {
		roots = append(roots, filepath.Join(os.Getenv(key), "Steam"))
	}
	return roots
}

func wide(s string) *uint16 {
	p, _ := syscall.UTF16PtrFromString(s)
	return p
}

func message(text string) {
	title, body := wide("Years in Autumn"), wide(text)
	syscall.NewLazyDLL("user32.dll").NewProc("MessageBoxW").Call(0, uintptr(unsafe.Pointer(body)), uintptr(unsafe.Pointer(title)), 0x10)
	runtime.KeepAlive(title)
	runtime.KeepAlive(body)
}

func openSteam() error {
	action, uri := wide("open"), wide("steam://rungameid/108600")
	status, _, _ := syscall.NewLazyDLL("shell32.dll").NewProc("ShellExecuteW").Call(
		0, uintptr(unsafe.Pointer(action)), uintptr(unsafe.Pointer(uri)), 0, 0, 1)
	runtime.KeepAlive(action)
	runtime.KeepAlive(uri)
	if status <= 32 {
		return errors.New("Start Steam and choose Project Zomboid in your library")
	}
	return nil
}

func pickFolder() (string, error) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	shell := syscall.NewLazyDLL("shell32.dll")
	ole := syscall.NewLazyDLL("ole32.dll")
	result, _, _ := ole.NewProc("OleInitialize").Call(0)
	if int32(result) < 0 {
		return "", errors.New("Choose the Project Zomboid folder with YIA.exe --game")
	}
	defer ole.NewProc("OleUninitialize").Call()
	var display, directory [260]uint16
	info := struct {
		owner, root    uintptr
		display, title *uint16
		flags          uint32
		callback, data uintptr
		image          int32
	}{display: &display[0], title: wide("Choose the Project Zomboid Steam folder"), flags: 0x51}
	id, _, _ := shell.NewProc("SHBrowseForFolderW").Call(uintptr(unsafe.Pointer(&info)))
	runtime.KeepAlive(info)
	if id == 0 {
		return "", nil
	}
	defer ole.NewProc("CoTaskMemFree").Call(id)
	ok, _, _ := shell.NewProc("SHGetPathFromIDListW").Call(id, uintptr(unsafe.Pointer(&directory[0])))
	if ok == 0 {
		return "", errors.New("Choose a local Steam folder")
	}
	return syscall.UTF16ToString(directory[:]), nil
}
