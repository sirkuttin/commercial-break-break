// vpad: a virtual game controller on an Android device (Linux uinput), for testing controller input
// as real hardware sends it: the D-pad as a HAT (joystick motion, not key events), 0..65535 sticks,
// and buttons. By default a clone of the Shield's "NVIDIA Controller v01.04" (bus BT, 0955:7214);
// -name, -vendor, -product and -bus make it another pad (see tools/qa/README.md).
// Runs as adb's shell user, which may open /dev/uinput. Commands, one per line:
//
//	hat L|R|U|D [holdms]   stick L|R|U|D [holdms]   btn CODE [holdms]
//	e TYPE CODE VALUE      s (SYN)                  drift on|off     w MS     q
//
// read from stdin, or with "-file PATH" from a command file it polls (each line appended runs
// once), so a PC can send commands with `adb shell "echo 'hat R' >> PATH"`.
package main

import (
	"bufio"
	"encoding/binary"
	"flag"
	"fmt"
	"os"
	"strconv"
	"strings"
	"sync"
	"syscall"
	"time"
)

const (
	uiSetEvBit   = 0x40045564
	uiSetKeyBit  = 0x40045565
	uiSetAbsBit  = 0x40045567
	uiSetMscBit  = 0x40045568
	uiDevCreate  = 0x5501
	uiDevDestroy = 0x5502
	evSyn        = 0
	evKey        = 1
	evAbs        = 3
	evMsc        = 4
)

var mu sync.Mutex
var f *os.File

func ioctl(req, arg uintptr) {
	if _, _, e := syscall.Syscall(syscall.SYS_IOCTL, f.Fd(), req, arg); e != 0 {
		fmt.Fprintln(os.Stderr, "ioctl", req, arg, e)
		os.Exit(2)
	}
}

func ev(t, c uint16, v int32) {
	now := time.Now()
	if strconv.IntSize == 32 {
		// 32-bit process: struct input_event has a 32-bit timeval (16 bytes).
		b := make([]byte, 16)
		binary.LittleEndian.PutUint32(b[0:], uint32(now.Unix()))
		binary.LittleEndian.PutUint32(b[4:], uint32(now.Nanosecond()/1000))
		binary.LittleEndian.PutUint16(b[8:], t)
		binary.LittleEndian.PutUint16(b[10:], c)
		binary.LittleEndian.PutUint32(b[12:], uint32(v))
		f.Write(b)
		return
	}
	b := make([]byte, 24)
	binary.LittleEndian.PutUint64(b[0:], uint64(now.Unix()))
	binary.LittleEndian.PutUint64(b[8:], uint64(now.Nanosecond()/1000))
	binary.LittleEndian.PutUint16(b[16:], t)
	binary.LittleEndian.PutUint16(b[18:], c)
	binary.LittleEndian.PutUint32(b[20:], uint32(v))
	f.Write(b)
}
func emit(t, c uint16, v int32) { mu.Lock(); ev(t, c, v); ev(evSyn, 0, 0); mu.Unlock() }

var drift bool
var dmu sync.Mutex

func dir(s string) (uint16, int32) {
	switch strings.ToUpper(s) {
	case "L":
		return 0, -1
	case "R":
		return 0, 1
	case "U":
		return 1, -1
	default:
		return 1, 1
	}
}

func hold(p []string, i int, def int) time.Duration {
	if len(p) > i {
		if n, e := strconv.Atoi(p[i]); e == nil {
			return time.Duration(n) * time.Millisecond
		}
	}
	return time.Duration(def) * time.Millisecond
}

func do(line string) bool {
	p := strings.Fields(line)
	if len(p) == 0 {
		return true
	}
	switch p[0] {
	case "hat":
		ax, v := dir(p[1])
		emit(evAbs, 16+ax, v)
		time.Sleep(hold(p, 2, 120))
		emit(evAbs, 16+ax, 0)
	case "stick":
		ax, v := dir(p[1])
		val := int32(65535)
		if v < 0 {
			val = 0
		}
		for _, fr := range []float64{0.3, 0.6, 1.0} {
			emit(evAbs, ax, int32(32768+float64(val-32768)*fr))
			time.Sleep(16 * time.Millisecond)
		}
		time.Sleep(hold(p, 2, 150))
		for _, fr := range []float64{0.5, 0.0} {
			emit(evAbs, ax, int32(32768+float64(val-32768)*fr))
			time.Sleep(16 * time.Millisecond)
		}
	case "btn":
		c, _ := strconv.Atoi(p[1])
		emit(evKey, uint16(c), 1)
		time.Sleep(hold(p, 2, 80))
		emit(evKey, uint16(c), 0)
	case "e":
		t, _ := strconv.Atoi(p[1])
		c, _ := strconv.Atoi(p[2])
		v, _ := strconv.Atoi(p[3])
		mu.Lock()
		ev(uint16(t), uint16(c), int32(v))
		mu.Unlock()
	case "s":
		emit(evSyn, 0, 0)
	case "drift":
		dmu.Lock()
		drift = len(p) > 1 && p[1] == "on"
		dmu.Unlock()
	case "w":
		time.Sleep(hold(p, 1, 100))
	case "q":
		ioctl(uiDevDestroy, 0)
		return false
	}
	return true
}

var (
	fName    = flag.String("name", "NVIDIA Controller v01.04", "device name")
	fVendor  = flag.Uint("vendor", 0x0955, "vendor id")
	fProduct = flag.Uint("product", 0x7214, "product id")
	fBus     = flag.Uint("bus", 0x05, "bus type")
	fFile    = flag.String("file", "", "command file to poll")
)

func main() {
	flag.Parse()
	var err error
	f, err = os.OpenFile("/dev/uinput", os.O_WRONLY|syscall.O_NONBLOCK, 0)
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
	ioctl(uiSetEvBit, evKey)
	ioctl(uiSetEvBit, evAbs)
	ioctl(uiSetEvBit, evMsc)
	ioctl(uiSetMscBit, 4)
	for _, k := range []uintptr{114, 115, 158, 164, 172, 217, 304, 305, 307, 308, 310, 311, 312, 313, 314, 315, 316, 317, 318, 715, 716, 717} {
		ioctl(uiSetKeyBit, k)
	}
	axes := []int{0, 1, 2, 3, 4, 5, 9, 10, 16, 17}
	for _, a := range axes {
		ioctl(uiSetAbsBit, uintptr(a))
	}
	// legacy struct uinput_user_dev: name[80], input_id, ff_effects_max, absmax/min/fuzz/flat[64]
	dev := make([]byte, 80+8+4+64*4*4)
	copy(dev, *fName)
	binary.LittleEndian.PutUint16(dev[80:], uint16(*fBus))
	binary.LittleEndian.PutUint16(dev[82:], uint16(*fVendor))
	binary.LittleEndian.PutUint16(dev[84:], uint16(*fProduct))
	binary.LittleEndian.PutUint16(dev[86:], 0x0001)
	off := 92
	for _, a := range axes {
		mx, mn, fz, fl := int32(65535), int32(0), int32(64), int32(64)
		if a == 16 || a == 17 {
			mx, mn, fz, fl = 1, -1, 0, 0
		}
		if a == 2 || a == 5 || a == 9 || a == 10 {
			fl = 0
		}
		binary.LittleEndian.PutUint32(dev[off+a*4:], uint32(mx))
		binary.LittleEndian.PutUint32(dev[off+256+a*4:], uint32(mn))
		binary.LittleEndian.PutUint32(dev[off+512+a*4:], uint32(fz))
		binary.LittleEndian.PutUint32(dev[off+768+a*4:], uint32(fl))
	}
	f.Write(dev)
	ioctl(uiDevCreate, 0)
	fmt.Fprintln(os.Stderr, "vpad created")
	time.Sleep(500 * time.Millisecond)
	mu.Lock()
	for _, a := range []uint16{0, 1, 2, 5} {
		ev(evAbs, a, 32768)
	}
	ev(evSyn, 0, 0)
	mu.Unlock()

	go func() {
		i := 0
		for {
			time.Sleep(50 * time.Millisecond)
			dmu.Lock()
			d := drift
			dmu.Unlock()
			if d {
				mu.Lock()
				ev(evAbs, 0, int32(32768+100+(i%2)*80))
				ev(evAbs, 1, int32(32768-100-(i%2)*80))
				ev(evSyn, 0, 0)
				mu.Unlock()
				i++
			}
		}
	}()

	if *fFile != "" {
		// poll an append-only command file; each complete line runs once
		os.WriteFile(*fFile, nil, 0666)
		var pos int64
		var pend string
		for {
			time.Sleep(20 * time.Millisecond)
			r, err := os.Open(*fFile)
			if err != nil {
				continue
			}
			st, _ := r.Stat()
			if st.Size() < pos {
				pos = 0
			}
			if st.Size() > pos {
				buf := make([]byte, st.Size()-pos)
				r.ReadAt(buf, pos)
				pos = st.Size()
				pend += string(buf)
				for {
					i := strings.IndexByte(pend, '\n')
					if i < 0 {
						break
					}
					line := pend[:i]
					pend = pend[i+1:]
					fmt.Fprintln(os.Stderr, time.Now().Format("15:04:05.000"), line)
					if !do(line) {
						return
					}
				}
			}
			r.Close()
		}
	}
	sc := bufio.NewScanner(os.Stdin)
	for sc.Scan() {
		if !do(sc.Text()) {
			return
		}
	}
	select {}
}
