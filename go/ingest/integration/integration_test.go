// End-to-end test: readings POSTed to the Go ingest handler are summarized by
// the C++ telemetry_cli. Bazel builds the C++ binary and passes its runfiles
// path as an argument (see BUILD.bazel).
package integration

import (
	"bytes"
	"flag"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"

	"github.com/charlesk40/bazel-ci-demo/go/ingest"
)

func TestIngestedReadingsFeedCLI(t *testing.T) {
	if flag.NArg() != 1 {
		t.Fatalf("usage: integration_test <path to telemetry_cli>, got %q", flag.Args())
	}
	cli := flag.Arg(0)

	csvPath := filepath.Join(t.TempDir(), "telemetry.csv")
	f, err := os.Create(csvPath)
	if err != nil {
		t.Fatal(err)
	}
	server := httptest.NewServer(ingest.NewHandler(f))
	defer server.Close()

	for _, batch := range []string{
		"1,temp_c,20\n1,voltage_v,28\n",
		"2,temp_c,30\n2,voltage_v,22.5\n",
	} {
		resp, err := http.Post(server.URL, "text/csv", strings.NewReader(batch))
		if err != nil {
			t.Fatal(err)
		}
		resp.Body.Close()
		if resp.StatusCode != http.StatusOK {
			t.Fatalf("POST %q: status %d", batch, resp.StatusCode)
		}
	}
	if err := f.Close(); err != nil {
		t.Fatal(err)
	}

	in, err := os.Open(csvPath)
	if err != nil {
		t.Fatal(err)
	}
	defer in.Close()
	var stdout, stderr bytes.Buffer
	cmd := exec.Command(cli)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = in, &stdout, &stderr
	if err := cmd.Run(); err != nil {
		t.Fatalf("telemetry_cli: %v\n%s", err, stderr.String())
	}

	// sensor, count, min, max, mean (tab-separated, sorted by sensor).
	want := "temp_c\t2\t20.000\t30.000\t25.000\n" +
		"voltage_v\t2\t22.500\t28.000\t25.250\n"
	if got := stdout.String(); got != want {
		t.Errorf("telemetry_cli output:\n%s\nwant:\n%s", got, want)
	}
}
