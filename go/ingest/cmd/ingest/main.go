// Command ingest runs the telemetry ingest HTTP server.
//
//	bazel run //go/ingest/cmd/ingest -- --addr=:8080 --out=/tmp/telemetry.csv
//	curl --data-binary $'1765300000000,temp_c,21.5\n' localhost:8080/telemetry
package main

import (
	"flag"
	"fmt"
	"log"
	"net/http"
	"os"

	"github.com/charlesk40/bazel-ci-demo/go/ingest"
)

func main() {
	addr := flag.String("addr", ":8080", "address to listen on")
	out := flag.String("out", "telemetry.csv", "CSV file to append readings to")
	flag.Parse()

	f, err := os.OpenFile(*out, os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o644)
	if err != nil {
		log.Fatal(err)
	}
	defer f.Close()

	mux := http.NewServeMux()
	mux.Handle("/telemetry", ingest.NewHandler(f))
	mux.HandleFunc("/healthz", func(w http.ResponseWriter, _ *http.Request) {
		fmt.Fprintln(w, "ok")
	})

	log.Printf("listening on %s, appending to %s", *addr, *out)
	log.Fatal(http.ListenAndServe(*addr, mux))
}
