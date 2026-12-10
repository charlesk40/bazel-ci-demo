// Package ingest receives telemetry readings over HTTP and appends them to a
// CSV file in the "timestamp_ms,sensor,value" format that
// //cpp/telemetry:telemetry_cli reads.
package ingest

import (
	"errors"
	"fmt"
	"io"
	"math"
	"net/http"
	"strconv"
	"strings"
	"sync"
)

// maxBodyBytes caps the size of one POST request.
const maxBodyBytes = 1 << 20

// Reading is one sensor value at one moment, e.g. "1765300000000,temp_c,21.5".
type Reading struct {
	TimestampMs int64
	Sensor      string
	Value       float64
}

// ParseLine parses a "timestamp_ms,sensor,value" line. It accepts the same
// input as the C++ telemetry.ParseLine, so everything ingested can be summarized.
func ParseLine(line string) (Reading, error) {
	fields := strings.Split(line, ",")
	if len(fields) != 3 {
		return Reading{}, fmt.Errorf("expected 3 comma-separated fields, got %d", len(fields))
	}
	for i := range fields {
		fields[i] = strings.TrimSpace(fields[i])
	}

	ts, err := strconv.ParseInt(fields[0], 10, 64)
	if err != nil {
		return Reading{}, fmt.Errorf("bad timestamp %q", fields[0])
	}
	if fields[1] == "" {
		return Reading{}, errors.New("empty sensor name")
	}
	v, err := strconv.ParseFloat(fields[2], 64)
	if err != nil || math.IsInf(v, 0) || math.IsNaN(v) {
		return Reading{}, fmt.Errorf("bad value %q", fields[2])
	}
	return Reading{TimestampMs: ts, Sensor: fields[1], Value: v}, nil
}

// CSV formats the reading as a "timestamp_ms,sensor,value" line.
func (r Reading) CSV() string {
	return fmt.Sprintf("%d,%s,%s\n", r.TimestampMs, r.Sensor, strconv.FormatFloat(r.Value, 'g', -1, 64))
}

// Handler accepts POSTed readings, one per line, and appends them to a writer.
// A request is all-or-nothing: if any line is invalid, nothing is written.
type Handler struct {
	mu  sync.Mutex
	out io.Writer
}

// NewHandler returns a Handler that appends accepted readings to out.
func NewHandler(out io.Writer) *Handler {
	return &Handler{out: out}
}

func (h *Handler) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		w.Header().Set("Allow", http.MethodPost)
		http.Error(w, "use POST", http.StatusMethodNotAllowed)
		return
	}
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxBodyBytes))
	if err != nil {
		http.Error(w, "request body too large or unreadable", http.StatusRequestEntityTooLarge)
		return
	}

	var batch strings.Builder
	count := 0
	for i, line := range strings.Split(string(body), "\n") {
		if strings.TrimSpace(line) == "" {
			continue
		}
		reading, err := ParseLine(line)
		if err != nil {
			http.Error(w, fmt.Sprintf("line %d: %v", i+1, err), http.StatusBadRequest)
			return
		}
		batch.WriteString(reading.CSV())
		count++
	}
	if count == 0 {
		http.Error(w, "no readings", http.StatusBadRequest)
		return
	}

	// One Write per request, under a lock, so concurrent batches don't interleave.
	h.mu.Lock()
	_, err = io.WriteString(h.out, batch.String())
	h.mu.Unlock()
	if err != nil {
		http.Error(w, "failed to store readings", http.StatusInternalServerError)
		return
	}
	fmt.Fprintf(w, "accepted %d\n", count)
}
