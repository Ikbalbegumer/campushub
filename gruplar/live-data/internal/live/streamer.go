package live

import (
	"encoding/json"
	"log"
	"sync"
	"time"
)

const (
	DefaultRate = 25
	MaxRate     = 200
)

// Streamer olaylari saniyede "rate" hizinda yayinlar. Durdurulmus baslar; izleyen yoksa veri harcamaz.
type Streamer struct {
	reader  *Reader
	hub     *Hub
	catalog *Catalog

	mu      sync.Mutex
	running bool
	rate    int
}

func NewStreamer(reader *Reader, hub *Hub, catalog *Catalog) *Streamer {
	return &Streamer{reader: reader, hub: hub, catalog: catalog, rate: DefaultRate}
}

func (s *Streamer) Start(rate int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.running, s.rate = true, rate
}

func (s *Streamer) Stop() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.running = false
}

func (s *Streamer) State() (running bool, rate int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.running, s.rate
}

func (s *Streamer) Run() {
	next := time.Now()
	for {
		running, rate := s.State()
		if !running || s.hub.Count() == 0 {
			time.Sleep(100 * time.Millisecond)
			next = time.Now()
			continue
		}
		event, err := s.reader.Next()
		if err != nil {
			log.Printf("Veri okunamadi: %v", err)
			time.Sleep(time.Second)
			continue
		}
		event = s.catalog.Adapt(event)
		event.Timestamp = time.Now().UTC().Format(time.RFC3339) // olay su an oluyormus gibi oynatilir
		message, err := json.Marshal(event)
		if err != nil {
			log.Printf("Olay JSON'a cevrilemedi: %v", err)
			continue
		}
		s.hub.Broadcast(message)
		next = next.Add(time.Second / time.Duration(rate))
		time.Sleep(time.Until(next))
	}
}
