// CampusHub Live Data Service: CSV'deki olaylari belirlenen hizda WebSocket ile yayinlar.
package main

import (
	"log"
	"net/http"
	"os"
	"strings"
	"time"

	"campushub-live-data/internal/live"
)

func main() {
	port := env("PORT", "8080")
	file, err := os.Open(env("DATA_FILE", "data/events_converted.csv"))
	if err != nil {
		log.Fatalf("Veri dosyasi acilamadi: %v", err)
	}
	defer file.Close()

	catalog := &live.Catalog{}
	if url := os.Getenv("EVENT_SERVICE_URL"); url != "" {
		go catalog.Watch(strings.TrimRight(url, "/"), 5*time.Second)
	}

	hub := live.NewHub()
	streamer := live.NewStreamer(live.NewReader(file), hub, catalog)
	go streamer.Run()

	server := &http.Server{
		Addr:              ":" + port,
		Handler:           live.Routes(hub, streamer),
		ReadHeaderTimeout: 5 * time.Second,
	}
	log.Printf("Live Data Service %s portunda dinliyor", port)
	log.Fatal(server.ListenAndServe())
}

func env(name, fallback string) string {
	if v := os.Getenv(name); v != "" {
		return v
	}
	return fallback
}
