package live

import (
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestCatalogMapsDatasetToRealEvents(t *testing.T) {
	status := http.StatusOK
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/events" {
			t.Errorf("beklenmeyen yol: %s", r.URL.Path)
		}
		w.WriteHeader(status)
		_, _ = w.Write([]byte(`[{"id":3,"title":"Konser"},{"id":8,"title":"Hackathon"}]`))
	}))
	defer server.Close()

	catalog := &Catalog{}
	raw := Event{UserID: 541312140, EventID: 44600063}
	if got := catalog.Adapt(raw); got.EventID != raw.EventID || got.UserID != 141 {
		t.Fatalf("liste yokken: %+v", got)
	}

	if err := catalog.Refresh(server.Client(), server.URL); err != nil {
		t.Fatal(err)
	}
	if got := catalog.Adapt(raw).EventID; got != 8 {
		t.Fatalf("eventId %d, beklenen 8", got)
	}

	// Servis hata verirse eldeki liste korunur
	status = http.StatusInternalServerError
	if err := catalog.Refresh(server.Client(), server.URL); err == nil {
		t.Fatal("hata bekleniyordu")
	}
	if got := catalog.Adapt(raw).EventID; got != 8 {
		t.Fatalf("hatadan sonra eventId %d, beklenen 8", got)
	}
}
