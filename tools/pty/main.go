// Linux/Android PTY relay for a single interactive session. The app chooses
// an absolute executable and arguments, never a shell command string.
package main

import (
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"os/signal"
	"strconv"
	"syscall"
	"time"
	"unsafe"
)

func ioctl(f *os.File, op uintptr, value unsafe.Pointer) error {
	_, _, err := syscall.Syscall(syscall.SYS_IOCTL, f.Fd(), op, uintptr(value))
	if err != 0 {
		return err
	}
	return nil
}
func resize(master *os.File, cols, rows int) error {
	if cols < 2 || cols > 1000 || rows < 2 || rows > 1000 {
		return errors.New("invalid terminal size")
	}
	size := [4]uint16{uint16(rows), uint16(cols)}
	return ioctl(master, syscall.TIOCSWINSZ, unsafe.Pointer(&size))
}
func slaveFor(master *os.File) (*os.File, error) {
	var id, unlock uint32
	if err := ioctl(master, syscall.TIOCSPTLCK, unsafe.Pointer(&unlock)); err != nil {
		return nil, err
	}
	if err := ioctl(master, syscall.TIOCGPTN, unsafe.Pointer(&id)); err != nil {
		return nil, err
	}
	return os.OpenFile(fmt.Sprintf("/dev/pts/%d", id), os.O_RDWR|syscall.O_NOCTTY, 0)
}

// Positive lengths carry exactly that many bytes. Zero precedes a resize.
func input(master *os.File, r io.Reader) error {
	var header [4]byte
	for {
		if _, err := io.ReadFull(r, header[:]); err != nil {
			return err
		}
		n := binary.BigEndian.Uint32(header[:])
		if n > 1<<20 {
			return errors.New("terminal input too large")
		}
		if n == 0 {
			if _, err := io.ReadFull(r, header[:]); err != nil {
				return err
			}
			if err := resize(master, int(binary.BigEndian.Uint16(header[:2])), int(binary.BigEndian.Uint16(header[2:]))); err != nil {
				return err
			}
		} else if _, err := io.CopyN(master, r, int64(n)); err != nil {
			return err
		}
	}
}

func run() error {
	if len(os.Args) < 4 {
		return errors.New("expected columns, rows and executable")
	}
	cols, _ := strconv.Atoi(os.Args[1])
	rows, _ := strconv.Atoi(os.Args[2])
	m, err := os.OpenFile("/dev/ptmx", os.O_RDWR|syscall.O_NOCTTY, 0)
	if err != nil {
		return err
	}
	defer m.Close()
	s, err := slaveFor(m)
	if err != nil {
		return err
	}
	defer s.Close()
	if err = resize(m, cols, rows); err != nil {
		return err
	}
	cmd := exec.Command(os.Args[3], os.Args[4:]...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = s, s, s
	cmd.SysProcAttr = &syscall.SysProcAttr{Setsid: true, Setctty: true, Ctty: 0}
	shutdown := make(chan os.Signal, 1)
	signal.Notify(shutdown, syscall.SIGTERM, syscall.SIGHUP)
	defer signal.Stop(shutdown)
	if err = cmd.Start(); err != nil {
		return err
	}
	s.Close()
	ended := make(chan error, 1)
	drained := make(chan struct{})
	stopped := make(chan struct{})
	go func() { ended <- cmd.Wait() }()
	go func() { io.Copy(os.Stdout, m); close(drained) }()
	go func() { input(m, os.Stdin); close(stopped) }()
	select {
	case err = <-ended:
		select {
		case <-drained:
		case <-time.After(time.Second):
		}
		return err
	case <-stopped:
	case <-shutdown:
	}
	syscall.Kill(-cmd.Process.Pid, syscall.SIGHUP)
	select {
	case <-ended:
	case <-time.After(time.Second):
		cmd.Process.Kill()
		<-ended
	}
	return nil
}
func main() {
	if err := run(); err != nil {
		fmt.Fprintln(os.Stderr, "Terminal:", err)
		os.Exit(1)
	}
}
