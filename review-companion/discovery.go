package main

import (
	"encoding/hex"
	"net"
	"strings"
	"time"
)

const discoveryPort = 8766

// Discovery reveals only public certificate identity and local address; the
// seven-digit invitation and session credentials are never broadcast.
// The device owner must compare the 64-bit fingerprint label displayed on
// the PC before sending the short code over certificate-pinned HTTPS.
func verificationLabel(fp string) string {
	if len(fp) != 64 {
		return ""
	}
	if _, err := hex.DecodeString(fp); err != nil {
		return ""
	}
	x := strings.ToUpper(fp[:16])
	return x[:4] + "-" + x[4:8] + "-" + x[8:12] + "-" + x[12:16]
}
func discoveryResponse(s *state, data []byte, peer net.IP) []byte {
	if !privateIPv4(peer) || peer.IsLoopback() || len(data) != 37 {
		return nil
	}
	q := string(data)
	if !strings.HasPrefix(q, "MC2?|") {
		return nil
	}
	nonce := q[5:]
	if _, err := hex.DecodeString(nonce); err != nil {
		return nil
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.expireLocked()
	endpoint := s.address
	// Match the local interface selected by the OS route to this peer.
	if len(s.addresses) > 1 {
		if route, err := net.DialUDP("udp4", nil, &net.UDPAddr{IP: peer, Port: discoveryPort}); err == nil {
			local := route.LocalAddr().(*net.UDPAddr).IP
			route.Close()
			for _, candidate := range s.addresses {
				h, _, _ := net.SplitHostPort(candidate)
				if local.Equal(net.ParseIP(h)) {
					endpoint = candidate
					break
				}
			}
		}
	}
	host, _, err := net.SplitHostPort(endpoint)
	if err != nil || net.ParseIP(host) == nil || net.ParseIP(host).IsLoopback() || s.invite == "" || s.token != "" {
		return nil
	}
	return []byte("MC2!|" + nonce + "|" + endpoint + "|" + s.fingerprint)
}
func listenDiscovery(s *state) (*net.UDPConn, error) {
	conn, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4zero, Port: discoveryPort})
	if err != nil {
		return nil, err
	}
	go func() {
		buf := make([]byte, 128)
		// One reply per source address per 250 ms, and a bounded map.
		last := map[string]time.Time{}
		for {
			n, peer, err := conn.ReadFromUDP(buf)
			if err != nil {
				return
			}
			now := time.Now()
			key := peer.IP.String()
			if t, ok := last[key]; ok && now.Sub(t) < 250*time.Millisecond {
				continue
			}
			response := discoveryResponse(s, buf[:n], peer.IP)
			if response == nil {
				continue
			}
			if len(last) >= 256 {
				for k, t := range last {
					if now.Sub(t) > time.Second {
						delete(last, k)
					}
				}
				if len(last) >= 256 {
					continue
				}
			}
			last[key] = now
			_, _ = conn.WriteToUDP(response, peer)
		}
	}()
	return conn, nil
}
