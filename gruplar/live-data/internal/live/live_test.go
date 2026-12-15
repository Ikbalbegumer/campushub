package live

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"
)

const sample = "timestamp,userId,eventId,action\n" +
	"1569888000,user_541312140,event_44600062,VIEW\n" +
	"bozuk,satir\n" +
	"1569888001,user_7,event_8,REGISTER\n"

func TestReaderSkipsBadRowsAndLoops(t *testing.T) {
	r := NewReader(strings.NewReader(sample))
	for i, want := range []int64{541312140, 7, 541312140, 7} {
		event, err := r.Next()
		if err != nil {
			t.Fatal(err)
		}
		if event.UserID != want {
			t.Fatalf("%d. olay: userId %d, beklenen %d", i, event.UserID, want)
		}
	}
}

func TestReaderWithoutValidRows(t *testing.T) {
	if _, err := NewReader(strings.NewReader("a,b,c,d\n")).Next(); err == nil {
		t.Fatal("hata bekleniyordu")
	}
}

func TestStreamStartStop(t *testing.T) {
	hub := NewHub()
	streamer := NewStreamer(NewReader(strings.NewReader(sample)), hub, &Catalog{})
	go streamer.Run()
	server := httptest.NewServer(Routes(hub, streamer))
	defer server.Close()

	post := func(path, body string, want int) {
		t.Helper()
		res, err := http.Post(server.URL+path, "application/json", strings.NewReader(body))
		if err != nil {
			t.Fatal(err)
		}
		res.Body.Close()
		if res.StatusCode != want {
			t.Fatalf("%s %s: %d, beklenen %d", path, body, res.StatusCode, want)
		}
	}

	conn, _, err := websocket.DefaultDialer.Dial("ws"+strings.TrimPrefix(server.URL, "http")+"/ws", nil)
	if err != nil {
		t.Fatal(err)
	}
	defer conn.Close()

	post("/stream/start", `{"rate":0}`, http.StatusBadRequest)
	post("/stream/start", `{"rate":100}`, http.StatusOK)

	_ = conn.SetReadDeadline(time.Now().Add(5 * time.Second))
	_, message, err := conn.ReadMessage()
	if err != nil {
		t.Fatal(err)
	}
	var got map[string]any
	if err := json.Unmarshal(message, &got); err != nil {
		t.Fatal(err)
	}
	if len(got) != 4 || got["userId"] != 141.0 || got["eventId"] != 44600062.0 || got["action"] != "VIEW" {
		t.Fatalf("beklenmeyen mesaj: %s", message)
	}
	if _, err := time.Parse(time.RFC3339, got["timestamp"].(string)); err != nil {
		t.Fatal(err)
	}

	post("/stream/stop", "", http.StatusOK)
	post("/stream/start", "", http.StatusOK)
	if running, rate := streamer.State(); !running || rate != DefaultRate {
		t.Fatalf("running=%v rate=%d", running, rate)
	}
}
