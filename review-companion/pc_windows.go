//go:build windows

package main

import (
	"errors"
	"os"
	"path/filepath"
	"runtime"
	"syscall"
	"unsafe"
)

var pcKernel = syscall.NewLazyDLL("kernel32.dll")
var pcShell = syscall.NewLazyDLL("shell32.dll")
var pcMemory = pcKernel.NewProc("GlobalMemoryStatusEx")
var pcDisk = pcKernel.NewProc("GetDiskFreeSpaceExW")
var pcUptime = pcKernel.NewProc("GetTickCount64")
var pcSystemTimes = pcKernel.NewProc("GetSystemTimes")
var pcShellExecute = pcShell.NewProc("ShellExecuteW")

type memStatus struct {
	Length, Load                                                                                         uint32
	TotalPhys, AvailPhys, TotalPageFile, AvailPageFile, TotalVirtual, AvailVirtual, AvailExtendedVirtual uint64
}
type winFiletime struct{ Low, High uint32 }

func filetimeNumber(t winFiletime) uint64 { return uint64(t.High)<<32 | uint64(t.Low) }

var prevIdle, prevTotal uint64

func pcSupported() bool { return true }
func pcMetrics() map[string]any {
	m := map[string]any{"platform": "Windows", "architecture": runtime.GOARCH, "logical_cpu": runtime.NumCPU()}
	ms := memStatus{Length: uint32(unsafe.Sizeof(memStatus{}))}
	if r, _, _ := pcMemory.Call(uintptr(unsafe.Pointer(&ms))); r != 0 {
		m["ram_total"] = ms.TotalPhys
		m["ram_free"] = ms.AvailPhys
		m["ram_percent"] = ms.Load
	}
	root := os.Getenv("SystemDrive")
	if len(root) == 2 && root[1] == ':' {
		p, _ := syscall.UTF16PtrFromString(root + "\\")
		var free, total, allfree uint64
		if r, _, _ := pcDisk.Call(uintptr(unsafe.Pointer(p)), uintptr(unsafe.Pointer(&free)), uintptr(unsafe.Pointer(&total)), uintptr(unsafe.Pointer(&allfree))); r != 0 {
			m["disk_total"] = total
			m["disk_free"] = free
		}
	}
	up, _, _ := pcUptime.Call()
	m["uptime_seconds"] = uint64(up) / 1000
	var idle, kernel, user winFiletime
	if r, _, _ := pcSystemTimes.Call(uintptr(unsafe.Pointer(&idle)), uintptr(unsafe.Pointer(&kernel)), uintptr(unsafe.Pointer(&user))); r != 0 {
		i, t := filetimeNumber(idle), filetimeNumber(kernel)+filetimeNumber(user)
		if prevTotal != 0 && t > prevTotal && i >= prevIdle && i-prevIdle <= t-prevTotal {
			m["cpu_percent"] = 100 * (t - prevTotal - (i - prevIdle)) / (t - prevTotal)
		}
		prevIdle, prevTotal = i, t
	}
	return m
}
func openPCMaintenance(action string) error {
	target := map[string]string{
		"system": "ms-settings:about", "storage": "ms-settings:storagesense", "network": "ms-settings:network-status",
		"updates": "ms-settings:windowsupdate", "display": "ms-settings:display", "sound": "ms-settings:sound",
	}[action]
	if action == "taskmanager" {
		var path [260]uint16
		n, _, _ := pcKernel.NewProc("GetSystemDirectoryW").Call(uintptr(unsafe.Pointer(&path[0])), uintptr(len(path)))
		if n == 0 || n >= uintptr(len(path)) {
			return errors.New("system directory unavailable")
		}
		target = filepath.Join(syscall.UTF16ToString(path[:]), "Taskmgr.exe")
	}
	if target == "" {
		return errors.New("not allowlisted")
	}
	verb, _ := syscall.UTF16PtrFromString("open")
	file, _ := syscall.UTF16PtrFromString(target)
	result, _, _ := pcShellExecute.Call(0, uintptr(unsafe.Pointer(verb)), uintptr(unsafe.Pointer(file)), 0, 0, 1)
	if result <= 32 {
		return errors.New("Windows blocked launch")
	}
	return nil
}
