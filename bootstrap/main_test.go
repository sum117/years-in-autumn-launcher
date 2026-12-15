package main

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
	"testing"
)

func TestCommandCheck(t *testing.T) {
	for _, args := range [][]string{{"--verify"}, {"--offline", "--prepare"}, {"--game", "game", "--data", "data", "--verify", "--uncapped"}} {
		if !commandCheck(args) {
			t.Errorf("expected a noninteractive check for %q", args)
		}
	}
	for _, args := range [][]string{nil, {"--join"}, {"--game", "--verify"}, {"--data", "--prepare"}, {"--steam", "game", "--verify"}} {
		if commandCheck(args) {
			t.Errorf("unexpected noninteractive mode for %q", args)
		}
	}
}

func TestLibraries(t *testing.T) {
	here := t.TempDir()
	one, two := filepath.Join(here, "Extra Library"), filepath.Join(here, "Öðrum")
	data := "\"libraryfolders\"\n{\n \"path\"   \"" + strings.ReplaceAll(one, "\\", "\\\\") + "\"\n" +
		"\"path\" \"" + strings.ReplaceAll(two, "\\", "\\\\") + "\"\n\"path\" \"relative\"\n}\n"
	if got := libraries([]byte(data)); !slices.Equal(got, []string{one, two}) {
		t.Fatal(got)
	}
}

func TestBootstrapUsesInstalledRuntime(t *testing.T) {
	outer := filepath.Join(t.TempDir(), "Steam & games", "ProjectZomboid")
	game := filepath.Join(outer, "projectzomboid")
	bin := filepath.Join(game, "jre64", "bin")
	if err := os.MkdirAll(bin, 0700); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(game, "projectzomboid.jar"), nil, 0600); err != nil {
		t.Fatal(err)
	}
	if gameFolder(outer) != "" {
		t.Fatal("Accepted a game without Java")
	}
	if err := os.WriteFile(filepath.Join(bin, javaName()), nil, 0600); err != nil {
		t.Fatal(err)
	}
	for _, dir := range []string{game, outer} {
		if locate(dir, nil) != game {
			t.Errorf("Could not resolve %s", dir)
		}
	}
	if locate("", []string{filepath.Join(outer, "projectzomboid.sh")}) != game {
		t.Fatal("Steam library hint lost")
	}
	if gameFolder(".") != "" {
		t.Fatal("Unexpected relative game path")
	}
}

func TestNoJavaOptionInjection(t *testing.T) {
	for _, name := range []string{"_JAVA_OPTIONS", "JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH"} {
		t.Setenv(name, "unused")
	}
	t.Setenv("SteamAppId", "108600")
	if !inSteam() {
		t.Fatal("Steam app ID is lost")
	}
	for _, entry := range cleanEnv() {
		if strings.HasSuffix(entry, "=unused") {
			t.Fatal("Inherited a local Java option")
		}
	}
	t.Setenv("SteamAppId", "")
	t.Setenv("SteamGameId", "")
	if err := run([]string{"--steam", "/nonexistent/test"}); err == nil {
		t.Fatal("Accepted a game command outside Steam")
	}
	if err := run([]string{"--game"}); err == nil {
		t.Fatal("Accepted an empty game folder")
	}
}
