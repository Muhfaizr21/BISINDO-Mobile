package handler

import (
	"net/http"

	"backend/internal/app"
)

func Handler(w http.ResponseWriter, r *http.Request) {
	app.ServeVercelPath("/api/health", w, r)
}
