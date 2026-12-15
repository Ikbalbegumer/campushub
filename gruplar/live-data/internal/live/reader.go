package live

import (
	"encoding/csv"
	"errors"
	"io"
	"strconv"
	"strings"
	"time"
)

// Event, web arayuzunun bekledigi mesaj bicimidir (kapsam madde 16).
type Event struct {
	Timestamp string `json:"timestamp"`
	UserID    int64  `json:"userId"`
	EventID   int64  `json:"eventId"`
	Action    string `json:"action"`
}

// Reader, CSV'yi satir satir okur; dosya bitince basa doner.
type Reader struct {
	src io.ReadSeeker
	csv *csv.Reader
}

func NewReader(src io.ReadSeeker) *Reader {
	return &Reader{src: src}
}

// Next siradaki gecerli olayi doner. Hatali satirlar atlanir.
func (r *Reader) Next() (Event, error) {
	rewinds := 0
	for {
		if r.csv == nil {
			if rewinds == 2 {
				return Event{}, errors.New("veri dosyasinda gecerli satir yok")
			}
			rewinds++
			if _, err := r.src.Seek(0, io.SeekStart); err != nil {
				return Event{}, err
			}
			r.csv = csv.NewReader(r.src)
		}
		record, err := r.csv.Read()
		if errors.Is(err, io.EOF) {
			r.csv = nil
			continue
		}
		var parseErr *csv.ParseError
		if errors.As(err, &parseErr) {
			continue
		}
		if err != nil {
			return Event{}, err
		}
		if event, ok := parse(record); ok {
			return event, nil
		}
	}
}

// parse: "1569888000,user_541312140,event_44600062,VIEW". Baslik satiri sayi olmadigi icin elenir.
func parse(record []string) (Event, bool) {
	if len(record) < 4 {
		return Event{}, false
	}
	seconds, err1 := strconv.ParseInt(strings.TrimSpace(record[0]), 10, 64)
	userID, err2 := strconv.ParseInt(strings.TrimPrefix(record[1], "user_"), 10, 64)
	eventID, err3 := strconv.ParseInt(strings.TrimPrefix(record[2], "event_"), 10, 64)
	if err1 != nil || err2 != nil || err3 != nil {
		return Event{}, false
	}
	return Event{
		Timestamp: time.Unix(seconds, 0).UTC().Format(time.RFC3339),
		UserID:    userID,
		EventID:   eventID,
		Action:    strings.TrimSpace(record[3]),
	}, true
}
