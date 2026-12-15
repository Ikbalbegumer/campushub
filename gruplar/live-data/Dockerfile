FROM golang:alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY cmd ./cmd
COPY internal ./internal
RUN CGO_ENABLED=0 go build -o /live-data ./cmd

FROM alpine:3
WORKDIR /app
COPY data/events_converted.csv ./data/events_converted.csv
COPY --from=build /live-data ./live-data
USER nobody
EXPOSE 8080
CMD ["./live-data"]
