// The bootstrap locates the bundled game JVM, then hands over to the launcher.
// It never writes to the Steam library or loads an optimizer into Steam.
package main

import (
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
)

const normalGame = 42

var library = regexp.MustCompile(`(?mi)^\s*"path"\s+"([^"\n]+)"`)

func libraries(data []byte) []string {
	var paths []string
	for _, match := range library.FindAllSubmatch(data, -1) {
		path := strings.ReplaceAll(string(match[1]), `\\`, `\`)
		if filepath.IsAbs(path) {
			paths = append(paths, filepath.Clean(path))
		}
	}
	return paths
}

func regular(path string) bool {
	info, err := os.Stat(path)
	return err == nil && info.Mode().IsRegular()
}

func javaName() string {
	if runtime.GOOS == "windows" {
		return "javaw.exe"
	}
	return "java"
}

func gameFolder(dir string) string {
	if !filepath.IsAbs(dir) {
		return ""
	}
	for _, game := range []string{dir, filepath.Join(dir, "projectzomboid")} {
		if regular(filepath.Join(game, "projectzomboid.jar")) && regular(filepath.Join(game, "jre64", "bin", javaName())) {
			return filepath.Clean(game)
		}
	}
	return ""
}

func locate(explicit string, original []string) string {
	if explicit != "" {
		path, err := filepath.Abs(explicit)
		if err != nil {
			return ""
		}
		return gameFolder(path)
	}
	for _, arg := range original {
		switch strings.ToLower(filepath.Base(arg)) {
		case "projectzomboid.sh", "projectzomboid64.exe", "projectzomboid64":
			if dir := gameFolder(filepath.Dir(arg)); dir != "" {
				return dir
			}
		}
	}
	var roots []string
	for _, root := range steamRoots() {
		if !filepath.IsAbs(root) {
			continue
		}
		roots = append(roots, root)
		data, err := os.ReadFile(filepath.Join(root, "steamapps", "libraryfolders.vdf"))
		if err == nil {
			roots = append(roots, libraries(data)...)
		}
	}
	for _, root := range roots {
		if dir := gameFolder(filepath.Join(root, "steamapps", "common", "ProjectZomboid")); dir != "" {
			return dir
		}
	}
	return ""
}

func cleanEnv() []string {
	var env []string
	for _, item := range os.Environ() {
		key, _, _ := strings.Cut(item, "=")
		switch strings.ToUpper(key) {
		case "CLASSPATH", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS":
		default:
			env = append(env, item)
		}
	}
	return env
}

func normal(original []string) error {
	if len(original) == 0 {
		return openSteam()
	}
	if !inSteam() || !filepath.IsAbs(original[0]) {
		return errors.New("Start Project Zomboid from Steam to use the Steam launch option")
	}
	// Use the exact argument vector provided by Steam. No shell or command string.
	cmd := exec.Command(original[0], original[1:]...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	return cmd.Run()
}

func inSteam() bool {
	return os.Getenv("SteamAppId") == "108600" || os.Getenv("SteamGameId") == "108600"
}

// Offline checks must return an exit status even on a desktop with a dialog tool.
func commandCheck(args []string) bool {
	for i := 0; i < len(args); i++ {
		switch args[i] {
		case "--game", "--data":
			i++
		case "--steam":
			return false
		case "--verify", "--prepare":
			return true
		}
	}
	return false
}

func run(args []string) error {
	self, err := os.Executable()
	if err != nil {
		return err
	}
	var requested string
	var options, original []string
	for i := 0; i < len(args); i++ {
		switch args[i] {
		case "--game":
			i++
			if i >= len(args) {
				return errors.New("Choose a Project Zomboid folder after --game")
			}
			requested = args[i]
		case "--steam":
			if !inSteam() || i+1 >= len(args) {
				return errors.New("Use --steam %command% only in the Project Zomboid Steam launch options")
			}
			original = args[i+1:]
			i = len(args)
		case "--normal":
			options = append(options, args[i])
		default:
			options = append(options, args[i])
		}
	}
	if len(options) == 1 && options[0] == "--normal" {
		return normal(original)
	}
	jar := filepath.Join(filepath.Dir(self), "YIA.jar")
	if !regular(jar) {
		return errors.New("Keep YIA and YIA.jar in the same folder. Extract the entire download first")
	}
	game := locate(requested, original)
	if game == "" && requested == "" && !commandCheck(args) {
		picked, err := pickFolder()
		if err != nil {
			return err
		}
		if picked == "" {
			return nil
		}
		game = gameFolder(picked)
	}
	if game == "" {
		return errors.New("Game not found. In Steam, choose Manage → Browse local files. Run YIA with --game followed by that folder")
	}
	java := filepath.Join(game, "jre64", "bin", javaName())
	cmd := exec.Command(java, append([]string{"-Xmx384m", "-Dyia.bootstrap=true", "-jar", jar, "--game", game}, options...)...)
	cmd.Env = cleanEnv()
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	if err := cmd.Run(); err != nil {
		var status *exec.ExitError
		if errors.As(err, &status) && status.ExitCode() == normalGame {
			return normal(original)
		}
		if errors.As(err, &status) && status.ExitCode() == 1 && !commandCheck(args) {
			return fmt.Errorf("The launcher could not continue. See the launcher message or run YIA.jar from a terminal")
		}
		return err
	}
	return nil
}

func main() {
	if len(os.Args) == 2 && os.Args[1] == "--loading-counters" {
		loadingCounters(os.Stdin, os.Stdout)
		return
	}
	if err := run(os.Args[1:]); err != nil {
		if commandCheck(os.Args[1:]) {
			fmt.Fprintln(os.Stderr, err)
		} else {
			message(err.Error())
		}
		os.Exit(1)
	}
}
