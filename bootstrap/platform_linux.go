package main

import (
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
)

// Linux metrics come from procfs in the launcher.
func loadingCounters(io.Reader, io.Writer) {}

func steamRoots() []string {
	home, _ := os.UserHomeDir()
	return []string{filepath.Join(home, ".steam", "steam"), filepath.Join(home, ".local", "share", "Steam"),
		filepath.Join(home, ".var", "app", "com.valvesoftware.Steam", "data", "Steam")}
}

func openSteam() error {
	url := "steam://rungameid/108600"
	if exe, err := exec.LookPath("steam"); err == nil {
		return exec.Command(exe, url).Run()
	}
	return exec.Command("xdg-open", url).Run()
}

func message(text string) {
	fmt.Fprintln(os.Stderr, text)
	if exe, err := exec.LookPath("zenity"); err == nil {
		_ = exec.Command(exe, "--error", "--no-markup", "--title=Years in Autumn", "--text="+text).Run()
	} else if exe, err := exec.LookPath("kdialog"); err == nil {
		_ = exec.Command(exe, "--error", text).Run()
	}
}

func pickFolder() (string, error) {
	if exe, err := exec.LookPath("zenity"); err == nil {
		b, _ := exec.Command(exe, "--file-selection", "--directory", "--title=Select the Project Zomboid Steam folder").Output()
		return strings.TrimSpace(string(b)), nil
	}
	if exe, err := exec.LookPath("kdialog"); err == nil {
		b, _ := exec.Command(exe, "--getexistingdirectory", os.Getenv("HOME"), "--title", "Select the Project Zomboid Steam folder").Output()
		return strings.TrimSpace(string(b)), nil
	}
	return "", fmt.Errorf("Cannot detect the Steam installation. Run YIA --game \"/path/to/ProjectZomboid\"")
}
