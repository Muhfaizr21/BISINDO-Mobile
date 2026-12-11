package handler

import (
	"net/http"
	"sync"

	"backend/internal/app"
)

var (
	once       sync.Once
	appHandler http.Handler
)

// Handler is the Vercel Serverless Function entrypoint for the BISINDO AI Go backend.
func Handler(w http.ResponseWriter, r *http.Request) {
	once.Do(func() {
		_, appHandler = app.NewHandler()
	})
	appHandler.ServeHTTP(w, r)
}
