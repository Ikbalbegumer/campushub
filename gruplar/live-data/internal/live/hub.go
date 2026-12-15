package live

import (
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

const (
	clientBuffer = 256
	writeTimeout = 5 * time.Second
)

// Hub bagli tarayicilari tutar. Her tarayiciya kendi goroutine'i yazar; yavas olan digerlerini bekletmez.
type Hub struct {
	mu      sync.Mutex
	clients map[chan []byte]struct{}
}

func NewHub() *Hub {
	return &Hub{clients: make(map[chan []byte]struct{})}
}

func (h *Hub) Count() int {
	h.mu.Lock()
	defer h.mu.Unlock()
	return len(h.clients)
}

// Broadcast mesaji herkese iletir. Kuyrugu dolan (yetisemeyen) istemcinin baglantisi kapatilir.
func (h *Hub) Broadcast(message []byte) {
	h.mu.Lock()
	defer h.mu.Unlock()
	for client := range h.clients {
		select {
		case client <- message:
		default:
			delete(h.clients, client)
			close(client)
		}
	}
}

func (h *Hub) add() chan []byte {
	client := make(chan []byte, clientBuffer)
	h.mu.Lock()
	h.clients[client] = struct{}{}
	h.mu.Unlock()
	return client
}

func (h *Hub) remove(client chan []byte) {
	h.mu.Lock()
	defer h.mu.Unlock()
	if _, ok := h.clients[client]; ok {
		delete(h.clients, client)
		close(client)
	}
}

// Serve baglanti kapanana kadar doner.
func (h *Hub) Serve(conn *websocket.Conn) {
	client := h.add()
	defer h.remove(client)

	go func() {
		defer conn.Close()
		for message := range client {
			_ = conn.SetWriteDeadline(time.Now().Add(writeTimeout))
			if err := conn.WriteMessage(websocket.TextMessage, message); err != nil {
				return
			}
		}
	}()

	// Istemciden veri beklenmez; okuma sadece baglantinin koptugunu anlamak icin
	conn.SetReadLimit(1024)
	for {
		if _, _, err := conn.ReadMessage(); err != nil {
			return
		}
	}
}
