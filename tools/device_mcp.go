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
	"path/filepath"
	"strconv"
	"strings"
	"syscall"
	"time"
	"unicode"
	"unicode/utf8"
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

// Keep the original broker shortcuts. A native gh login takes precedence for
// overlapping commands. gh-full and gh-linked also work without any guessing.
func useNative(args []string) bool {
	if len(args) == 0 {
		return true
	}
	switch args[0] {
	case "ls", "cat", "stage", "log":
		return false
	}
	if os.Getenv("AGY_WORKSPACE_KEY") == "" {
		return true
	}
	if len(args) == 2 {
		switch args[0] + " " + args[1] {
		case "repo clone":
			return false
		case "auth status", "repo list", "repo view", "pr list", "issue list":
			if os.Getenv("GH_TOKEN") != "" || os.Getenv("GITHUB_TOKEN") != "" {
				return true
			}
			if _, err := os.Stat(filepath.Join(os.Getenv("GH_CONFIG_DIR"), "hosts.yml")); err == nil {
				return true
			}
			return os.Getenv("AGY_LINKED_REPO") != "1"
		}
	}
	return true
}

func main() {
	token := os.Getenv("AGY_DEVICE_TOKEN")
	os.Unsetenv("AGY_DEVICE_TOKEN")
	client := &http.Client{Transport: &http.Transport{Proxy: nil, DisableKeepAlives: true},
		Timeout: 29 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
	name := filepath.Base(os.Args[0])
	if name == "gh" && os.Getenv("AGY_GH_CLI") != "" && useNative(os.Args[1:]) {
		binary := os.Getenv("AGY_GH_CLI")
		os.Unsetenv("AGY_WORKSPACE_KEY")
		if err := syscall.Exec(binary, append([]string{"gh"}, os.Args[1:]...), os.Environ()); err != nil {
			fmt.Fprintln(os.Stderr, "GitHub CLI launch failed:", err)
			os.Exit(1)
		}
	}
	if name == "gh-linked" {
		name = "gh"
	}
	if name == "gh" || name == "project" {
		if err := command(client, name, os.Args[1:]); err != nil {
			fmt.Fprintln(os.Stderr, clean(err.Error()))
			os.Exit(1)
		}
		return
	}
	if token == "" {
		os.Exit(1)
	}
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

// Only supported commands reach the broker. Credentials and remote URLs are never CLI arguments.
func clean(text string) string {
	return strings.Map(func(r rune) rune {
		if r != '\n' && r != '\t' && (unicode.IsControl(r) || unicode.In(r, unicode.Cf)) {
			return -1
		}
		return r
	}, text)
}

func command(client *http.Client, name string, args []string) error {
	help := "Agy GitHub commands for the connected repo:\n  gh auth status | repo view | repo list | repo clone (source snapshot)\n  gh ls [path] [offset] | cat path [offset] | log | pr list | issue list\n  gh stage path < file  (review draft in GitHub tab)"
	if name == "project" {
		help = "Agy storage: project status\n  project ls [path] [offset] | cat path [offset] | mkdir path\n  project find query [path] | copy path new-name | rename path new-name | rmdir path\n  project stat path | grep query path | patch path revision match < replacement | append path revision < file\n  project write path [revision] < file"
	}
	if len(args) == 0 || args[0] == "--help" || args[0] == "help" || args[0] == "-h" {
		fmt.Println(help)
		return nil
	}
	tool := ""
	fields := map[string]any{}
	invalid := fmt.Errorf("Unsupported arguments. %s", help)
	switch name + " " + strings.Join(args, " ") {
	case "project status":
		tool = "project_status"
	case "gh auth status", "gh repo list":
		tool = "github_status"
	case "gh repo view":
		tool = "github_repo"
	case "gh repo clone":
		tool = "github_import"
	case "gh issue list", "gh pr list", "gh log":
		tool = "github_activity"
		fields["kind"] = map[string]string{"issue": "issues", "pr": "pulls", "log": "commits"}[args[0]]
	default:
		switch name + " " + args[0] {
		case "project ls", "project cat", "gh ls", "gh cat":
			if len(args) > 3 || (args[0] == "cat" && len(args) < 2) {
				return invalid
			}
			tool = "github_read"
			if name == "project" {
				if args[0] == "ls" {
					tool = "project_list"
				} else {
					tool = "project_read"
				}
			}
			if len(args) >= 2 && args[1] != "." {
				fields["path"] = args[1]
			}
			if len(args) == 3 {
				n, err := strconv.Atoi(args[2])
				if err != nil || n < 0 {
					return invalid
				}
				fields["offset"] = n
			}
		case "project stat":
			if len(args) != 2 {
				return invalid
			}
			tool = "project_stat"
			fields["path"] = args[1]
		case "project grep":
			if len(args) != 3 {
				return invalid
			}
			tool = "project_grep"
			fields["query"] = args[1]
			fields["path"] = args[2]
		case "project find":
			if len(args) < 2 || len(args) > 3 {
				return invalid
			}
			tool = "project_find"
			fields["query"] = args[1]
			if len(args) == 3 && args[2] != "." {
				fields["path"] = args[2]
			}
		case "project copy", "project rename":
			if len(args) != 3 {
				return invalid
			}
			tool = "project_" + args[0]
			fields["path"] = args[1]
			fields["name"] = args[2]
		case "project mkdir", "project rmdir":
			if len(args) != 2 {
				return invalid
			}
			tool = "project_" + args[0]
			fields["path"] = args[1]
		case "gh stage", "project write", "project patch", "project append":
			if args[0] == "patch" {
				if len(args) != 4 {
					return invalid
				}
				fields["match"] = args[3]
				args = args[:3]
			}
			if len(args) < 2 || len(args) > 3 || (name == "gh" && len(args) != 2) || (args[0] == "append" && len(args) != 3) {
				return invalid
			}
			tool = "github_stage"
			if name == "project" {
				tool = "project_" + args[0]
			}
			if len(args) == 3 {
				fields["revision"] = args[2]
			}
			fields["path"] = args[1]
			if stat, err := os.Stdin.Stat(); err != nil || stat.Mode()&os.ModeCharDevice != 0 {
				return fmt.Errorf("Use stdin redirection: %s %s path < file", name, args[0])
			}
			body, err := io.ReadAll(io.LimitReader(os.Stdin, 20001))
			if err != nil || len(body) > 20000 || !utf8.Valid(body) {
				return fmt.Errorf("Expected UTF-8 text up to 20000 bytes")
			}
			fields["content"] = string(body)
		default:
			return invalid
		}
	}
	key := os.Getenv("AGY_WORKSPACE_KEY")
	if key == "" {
		return fmt.Errorf("Enable Connect device tools in Setup and restart this terminal")
	}
	line, err := json.Marshal(map[string]any{"jsonrpc": "2.0", "method": "tools/call", "id": 1, "params": map[string]any{"name": tool, "arguments": fields}})
	if err != nil || len(line) > 32768 {
		return fmt.Errorf("Encoded request exceeds 32 KiB")
	}
	data, err := relay(client, key, line)
	if err != nil {
		return fmt.Errorf("Start Device tools in Setup and retry (%v)", err)
	}
	var response struct {
		Result struct{ Content []struct{ Text string } }
		Error  *struct{ Message string }
	}
	if json.Unmarshal(data, &response) != nil {
		return fmt.Errorf("Invalid bridge response")
	}
	if response.Error != nil {
		return fmt.Errorf("%s", response.Error.Message)
	}
	var result struct {
		Text, Error, Revision string
		Next                  *int `json:"next_offset"`
	}
	if len(response.Result.Content) != 1 || json.Unmarshal([]byte(response.Result.Content[0].Text), &result) != nil {
		return fmt.Errorf("Unexpected tool response")
	}
	if result.Error != "" {
		return fmt.Errorf("%s", result.Error)
	}
	if result.Revision != "" {
		fmt.Fprintln(os.Stderr, "revision:", clean(result.Revision))
	}
	if result.Next != nil {
		fmt.Fprintln(os.Stderr, "next_offset:", *result.Next)
	}
	if args[0] == "cat" {
		fmt.Print(clean(result.Text))
	} else {
		fmt.Println(clean(result.Text))
	}
	return nil
}
