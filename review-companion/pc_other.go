//go:build !windows

package main

import "errors"

func pcSupported() bool              { return false }
func pcMetrics() map[string]any      { return nil }
func openPCMaintenance(string) error { return errors.New("Windows only") }
