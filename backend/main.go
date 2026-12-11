package main

import (
	"fmt"
	"log"
	"net/http"

	"backend/internal/app"
)

func main() {
	cfg, handler := app.NewHandler()

	log.Printf("Starting Sign Language Translator Backend on port %s", cfg.Port)
	log.Printf("Connecting to Supabase at: %s", cfg.SupabaseURL)

	serverAddr := fmt.Sprintf(":%s", cfg.Port)
	log.Printf("Server listening on http://localhost%s", serverAddr)

	if err := http.ListenAndServe(serverAddr, handler); err != nil {
		log.Fatalf("Server stopped: %v", err)
	}
}
