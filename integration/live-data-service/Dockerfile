# Grup 6 (Live Data Service) icin GECICI entegrasyon katmani.
#
# Veri seti, go.mod ve go.sum Grup 6'nin reposundan ("upstream") oldugu gibi alinir. Bu klasordeki Go
# kodu onlarin cmd/ ve internal/ klasorlerinin yerine gecer, cunku web arayuzu (Grup 1) ile uyusmuyordu:
#   - JSON alanlari "Timestamp, UserID..." idi; arayuz "timestamp, userId, eventId, action" bekliyor
#   - /stream/start ve /stream/stop yoktu; arayuzdeki baslat/durdur dugmeleri 502 aliyordu
#   - /health ortak JSON formatinda degildi; istemci listesi kilitsizdi; veri bitince akis duruyordu
# Grup 6 bunlari kendi reposunda duzeltince bu klasor silinip compose'da onlarin adresi kullanilabilir.
FROM golang:alpine AS build
WORKDIR /src
COPY --from=upstream go.mod go.sum ./
RUN go mod download
COPY cmd ./cmd
COPY internal ./internal
RUN go test ./... && CGO_ENABLED=0 go build -o /live-data ./cmd

FROM alpine:3
WORKDIR /app
COPY --from=upstream data/events_converted.csv ./data/events_converted.csv
COPY --from=build /live-data ./live-data
USER nobody
EXPOSE 8080
CMD ["./live-data"]
