package main

import (
	"fmt"
	"io"
	"math"
	"os"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"unsafe"
)

// The system commit counters can also be read without the performance
// counter database. The x64 PERFORMANCE_INFORMATION layout is 104 bytes.
func commitPercent() string {
	read := syscall.NewLazyDLL("kernel32.dll").NewProc("K32GetPerformanceInfo")
	if read.Find() != nil {
		return "-"
	}
	var info struct {
		size        uint32
		_           uint32
		used, limit uintptr
		_           [8]uintptr
		_           [3]uint32
	}
	info.size = uint32(unsafe.Sizeof(info))
	ok, _, _ := read.Call(uintptr(unsafe.Pointer(&info)), uintptr(info.size))
	if ok == 0 || info.limit == 0 || info.used > info.limit {
		return "-"
	}
	return fmt.Sprint(int64(math.Round(float64(info.used) * 100 / float64(info.limit))))
}

// Query only the launched game's working set peak. The handle grants no
// access to the contents of the process. Keep it for the same game lifetime.
func openGame(pid string) syscall.Handle {
	n, err := strconv.ParseUint(pid, 10, 32)
	if err != nil || n == 0 {
		return 0
	}
	const queryLimitedInformation = 0x1000
	h, err := syscall.OpenProcess(queryLimitedInformation, false, uint32(n))
	if err != nil {
		return 0
	}
	return h
}

var memoryInfo = syscall.NewLazyDLL("kernel32.dll").NewProc("K32GetProcessMemoryInfo")

func peakMiB(h syscall.Handle) string {
	if h == 0 || memoryInfo.Find() != nil {
		return "-"
	}
	// PROCESS_MEMORY_COUNTERS on x64. Sizes are bytes.
	var info struct {
		size, pageFaults uint32
		peak, working    uintptr
		_                [6]uintptr
	}
	info.size = uint32(unsafe.Sizeof(info))
	ok, _, _ := memoryInfo.Call(uintptr(h), uintptr(unsafe.Pointer(&info)), uintptr(info.size))
	if ok == 0 || info.peak == 0 || info.peak < info.working {
		return "-"
	}
	return fmt.Sprint(info.peak >> 20)
}

// Serve one aggregate reading per launcher request, even when Windows
// performance counters are unavailable. No process enumeration or paths.
func loadingCounters(in io.Reader, out io.Writer) {
	pid := os.Getenv("YIA_GAME_COUNTER_PID")
	game := openGame(pid)
	if game != 0 {
		defer syscall.CloseHandle(game)
	}
	sample, closeQuery := systemCounters()
	defer closeQuery()
	var request [1]byte
	for {
		if _, err := io.ReadFull(in, request[:]); err != nil || request[0] != '?' {
			return
		}
		fields := sample()
		if fields[0] == "-" {
			fields[0] = commitPercent()
		}
		line := strings.Join(fields[:], " ")
		if pid != "" {
			line += " " + peakMiB(game)
		}
		if _, err := fmt.Fprintln(out, line); err != nil {
			return
		}
	}
}

func systemCounters() (func() [5]string, func()) {
	unavailable := func() [5]string { return [5]string{"-", "-", "-", "-", "-"} }
	noop := func() {}
	root := os.Getenv("SystemRoot")
	if !filepath.IsAbs(root) {
		return unavailable, noop
	}
	pdh := syscall.NewLazyDLL(filepath.Join(root, "System32", "pdh.dll"))
	open := pdh.NewProc("PdhOpenQueryW")
	closeQuery := pdh.NewProc("PdhCloseQuery")
	add := pdh.NewProc("PdhAddEnglishCounterW")
	collect := pdh.NewProc("PdhCollectQueryData")
	value := pdh.NewProc("PdhGetFormattedCounterValue")
	for _, p := range []*syscall.LazyProc{open, closeQuery, add, collect, value} {
		if p.Find() != nil {
			return unavailable, noop
		}
	}
	var q uintptr
	if status, _, _ := open.Call(0, 0, uintptr(unsafe.Pointer(&q))); status != 0 {
		return unavailable, noop
	}
	counters := []struct {
		path   string
		factor float64
		handle uintptr
	}{
		{"\\Memory\\% Committed Bytes In Use", 1, 0},
		{"\\Memory\\Pages Input/sec", 1, 0},
		{"\\Memory\\Pages Output/sec", 1, 0},
		{"\\PhysicalDisk(_Total)\\Disk Read Bytes/sec", 1.0 / 1024, 0},
		{"\\PhysicalDisk(_Total)\\Avg. Disk sec/Read", 1000000, 0},
	}
	for i := range counters {
		c := &counters[i]
		key := wide(c.path)
		if status, _, _ := add.Call(q, uintptr(unsafe.Pointer(key)), 0, uintptr(unsafe.Pointer(&c.handle))); status != 0 {
			c.handle = 0
		}
		runtime.KeepAlive(key)
	}
	const asDouble = 0x00000200
	const noCap = 0x00008000
	return func() [5]string {
		status, _, _ := collect.Call(q)
		fields := [5]string{"-", "-", "-", "-", "-"}
		for i, c := range counters {
			if status != 0 || c.handle == 0 {
				continue
			}
			// PDH_FMT_COUNTERVALUE on x64. The union starts on an eight-byte boundary.
			var result struct {
				status uint32
				_      uint32
				number float64
			}
			rc, _, _ := value.Call(c.handle, asDouble|noCap, 0, uintptr(unsafe.Pointer(&result)))
			n := result.number * c.factor
			if rc == 0 && result.status <= 1 && n >= 0 && n < 1e12 {
				fields[i] = fmt.Sprint(int64(math.Round(n)))
			}
		}
		return fields
	}, func() { closeQuery.Call(q) }
}
