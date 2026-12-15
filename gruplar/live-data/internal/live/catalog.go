package live

import (
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net/http"
	"sync"
	"time"
)

// simulatedUsers: veri setindeki 9 haneli musteri numaralari 1..1000 arasina indirgenir.
const simulatedUsers = 1000

// Catalog, veri setindeki urun numaralarini Club/Event Service'teki gercek etkinliklere esler.
// Boylece panelde "Etkinlik #44600062" yerine CampusHub etkinlikleri gorunur.
type Catalog struct {
	mu  sync.RWMutex
	ids []int64
}

// Refresh etkinlik listesini yeniler. Hata olursa eldeki liste korunur.
func (c *Catalog) Refresh(client *http.Client, baseURL string) error {
	res, err := client.Get(baseURL + "/events")
	if err != nil {
		return err
	}
	defer res.Body.Close()
	if res.StatusCode != http.StatusOK {
		return fmt.Errorf("GET /events: HTTP %d", res.StatusCode)
	}
	var events []struct {
		ID int64 `json:"id"`
	}
	if err := json.NewDecoder(io.LimitReader(res.Body, 1<<20)).Decode(&events); err != nil {
		return err
	}
	ids := make([]int64, len(events))
	for i, e := range events {
		ids[i] = e.ID
	}
	c.mu.Lock()
	c.ids = ids
	c.mu.Unlock()
	return nil
}

// Watch listeyi duzenli yeniler; yeni eklenen etkinlikler de akisa girer.
func (c *Catalog) Watch(baseURL string, every time.Duration) {
	client := &http.Client{Timeout: 5 * time.Second}
	for {
		if err := c.Refresh(client, baseURL); err != nil {
			log.Printf("Etkinlik listesi alinamadi: %v", err)
		}
		time.Sleep(every)
	}
}

// Adapt olayi CampusHub'a uyarlar. Etkinlik listesi yoksa veri setindeki etkinlik numarasi kalir.
func (c *Catalog) Adapt(e Event) Event {
	e.UserID = e.UserID%simulatedUsers + 1
	c.mu.RLock()
	defer c.mu.RUnlock()
	if n := int64(len(c.ids)); n > 0 {
		e.EventID = c.ids[e.EventID%n]
	}
	return e
}
