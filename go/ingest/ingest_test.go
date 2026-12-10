package ingest

import (
	"bytes"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestParseLineValid(t *testing.T) {
	got, err := ParseLine(" 1765300000000 , temp_c , 21.5\r")
	if err != nil {
		t.Fatalf("ParseLine: %v", err)
	}
	want := Reading{TimestampMs: 1765300000000, Sensor: "temp_c", Value: 21.5}
	if got != want {
		t.Errorf("got %+v, want %+v", got, want)
	}
}

// Mirrors the rejected inputs in //cpp/telemetry:telemetry_test.
func TestParseLineRejects(t *testing.T) {
	for _, line := range []string{
		"timestamp_ms,sensor,value", // header
		"",
		"1,temp_c",     // too few fields
		"1,temp_c,2,3", // too many fields
		"1,temp_c,abc", // bad value
		"1.5,temp_c,2", // bad timestamp
		"1,,2",         // empty sensor
		"1,temp_c,nan", // non-finite value
		"1,temp_c,inf",
	} {
		if r, err := ParseLine(line); err == nil {
			t.Errorf("ParseLine(%q) = %+v, want error", line, r)
		}
	}
}

func TestCSVRoundTrip(t *testing.T) {
	r := Reading{TimestampMs: 42, Sensor: "voltage_v", Value: 28.1}
	if got, want := r.CSV(), "42,voltage_v,28.1\n"; got != want {
		t.Errorf("CSV() = %q, want %q", got, want)
	}
	back, err := ParseLine(strings.TrimSuffix(r.CSV(), "\n"))
	if err != nil || back != r {
		t.Errorf("round trip = %+v, %v; want %+v", back, err, r)
	}
}

func post(t *testing.T, h http.Handler, method, body string) *httptest.ResponseRecorder {
	t.Helper()
	rec := httptest.NewRecorder()
	h.ServeHTTP(rec, httptest.NewRequest(method, "/telemetry", strings.NewReader(body)))
	return rec
}

func TestHandlerAppendsReadings(t *testing.T) {
	var out bytes.Buffer
	h := NewHandler(&out)

	rec := post(t, h, http.MethodPost, "1,temp_c,20.5\n\n2,voltage_v,28\n")
	if rec.Code != http.StatusOK || rec.Body.String() != "accepted 2\n" {
		t.Fatalf("got %d %q", rec.Code, rec.Body.String())
	}
	post(t, h, http.MethodPost, "3,temp_c,21")

	if got, want := out.String(), "1,temp_c,20.5\n2,voltage_v,28\n3,temp_c,21\n"; got != want {
		t.Errorf("stored %q, want %q", got, want)
	}
}

func TestHandlerRejectsWholeBatchOnBadLine(t *testing.T) {
	var out bytes.Buffer
	rec := post(t, NewHandler(&out), http.MethodPost, "1,temp_c,20.5\nthis line is corrupted\n")
	if rec.Code != http.StatusBadRequest || !strings.Contains(rec.Body.String(), "line 2") {
		t.Errorf("got %d %q, want 400 mentioning line 2", rec.Code, rec.Body.String())
	}
	if out.Len() != 0 {
		t.Errorf("stored %q, want nothing", out.String())
	}
}

func TestHandlerRejectsEmptyBodyAndWrongMethod(t *testing.T) {
	h := NewHandler(&bytes.Buffer{})
	if rec := post(t, h, http.MethodPost, "\n \n"); rec.Code != http.StatusBadRequest {
		t.Errorf("empty body: got %d, want 400", rec.Code)
	}
	if rec := post(t, h, http.MethodGet, ""); rec.Code != http.StatusMethodNotAllowed {
		t.Errorf("GET: got %d, want 405", rec.Code)
	}
}
