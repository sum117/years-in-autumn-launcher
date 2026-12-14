package main

import (
	"fmt"
	"io"
	"math"
	"os"
	"path/filepath"
	"runtime"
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

// Serve one aggregate reading per launcher request. No process enumeration,
// machine names, volume names, application paths, or administrator rights.
func loadingCounters(in io.Reader, out io.Writer) {
	root := os.Getenv("SystemRoot")
	if !filepath.IsAbs(root) {
		return
	}
	pdh := syscall.NewLazyDLL(filepath.Join(root, "System32", "pdh.dll"))
	open := pdh.NewProc("PdhOpenQueryW")
	closeQuery := pdh.NewProc("PdhCloseQuery")
	add := pdh.NewProc("PdhAddEnglishCounterW")
	collect := pdh.NewProc("PdhCollectQueryData")
	value := pdh.NewProc("PdhGetFormattedCounterValue")
	for _, p := range []*syscall.LazyProc{open, closeQuery, add, collect, value} {
		if p.Find() != nil {
			return
		}
	}
	var q uintptr
	if status, _, _ := open.Call(0, 0, uintptr(unsafe.Pointer(&q))); status != 0 {
		return
	}
	defer closeQuery.Call(q)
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
	var request [1]byte
	for {
		if _, err := io.ReadFull(in, request[:]); err != nil || request[0] != '?' {
			return
		}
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
		if fields[0] == "-" {
			fields[0] = commitPercent()
		}
		if _, err := fmt.Fprintln(out, fields[0], fields[1], fields[2], fields[3], fields[4]); err != nil {
			return
		}
	}
}
