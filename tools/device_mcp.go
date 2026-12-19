// device_mcp relays newline-delimited MCP from agy to the app's fixed loopback
// endpoint. No credentials on argv, redirects, proxy settings or request logs.
package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"os"
	"time"
)

func relay(client *http.Client, token string, line []byte) ([]byte, error) {
	req, err := http.NewRequest(http.MethodPost, "http://127.0.0.1:8765/mcp", bytes.NewReader(line))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("Accept", "application/json, text/event-stream")
	req.Header.Set("X-Agy-Token", token)
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == 202 {
		_, err = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
		return nil, err
	}
	if resp.StatusCode != 200 {
		return nil, fmt.Errorf("bridge HTTP %d", resp.StatusCode)
	}
	var out bytes.Buffer
	data, err := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
	if err != nil {
		return nil, err
	}
	if err = json.Compact(&out, data); err != nil {
		return nil, err
	}
	return out.Bytes(), nil
}

func main() {
	token := os.Getenv("AGY_DEVICE_TOKEN")
	os.Unsetenv("AGY_DEVICE_TOKEN")
	if token == "" {
		os.Exit(1)
	}
	client := &http.Client{Transport: &http.Transport{Proxy: nil, DisableKeepAlives: true},
		Timeout: 29 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
	input := bufio.NewScanner(os.Stdin)
	input.Buffer(make([]byte, 4096), 32768)
	for input.Scan() {
		line := bytes.TrimSpace(input.Bytes())
		if len(line) == 0 {
			continue
		}
		reply, err := relay(client, token, line)
		if err != nil {
			fmt.Fprintln(os.Stderr, "Android device bridge unavailable. Restart the bridge and agent.")
			os.Exit(1)
		}
		if len(reply) > 0 {
			if _, err = fmt.Fprintln(os.Stdout, string(reply)); err != nil {
				return
			}
		}
	}
	if input.Err() != nil {
		os.Exit(1)
	}
}
