package app

import (
	"context"
	"log"
	"net/http"
	"sync"
	"time"

	"backend/internal/config"
	"backend/internal/controllers"
	"backend/internal/middleware"
	"backend/internal/repositories"
	"backend/internal/routes"
	"backend/internal/services"
	"backend/internal/supabase"
)

// NewHandler wires configuration, Supabase repositories, services, controllers, and CORS middleware.
func NewHandler() (*config.Config, http.Handler) {
	cfg := config.LoadConfig()

	supabaseClient := supabase.NewClient(cfg)
	historyRepo := repositories.NewSupabaseHistoryRepository(supabaseClient)
	learnRepo := repositories.NewSupabaseLearnRepository(supabaseClient)

	historyService := services.NewHistoryService(historyRepo)
	learnService := services.NewLearnService(learnRepo)

	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	sbHealth := supabaseClient.CheckHealth(ctx)
	if sbHealth.Connected {
		log.Printf("Supabase status: connected (Auth: %s, REST: %s)", sbHealth.AuthService, sbHealth.RESTService)
	} else {
		log.Printf("Supabase warning: %s", sbHealth.Error)
	}

	healthCtrl := controllers.NewHealthController(supabaseClient)
	historyCtrl := controllers.NewHistoryController(historyService)
	learnCtrl := controllers.NewLearnController(learnService)

	router := routes.SetupRoutes(routes.RouterParams{
		HealthController:  healthCtrl,
		HistoryController: historyCtrl,
		LearnController:   learnCtrl,
	})

	return cfg, middleware.EnableCORS(router)
}

var (
	vercelOnce    sync.Once
	vercelHandler http.Handler
)

// ServeVercelPath dispatches a Vercel Serverless Function request using an explicit route path.
func ServeVercelPath(routePath string, w http.ResponseWriter, r *http.Request) {
	vercelOnce.Do(func() {
		_, vercelHandler = NewHandler()
	})
	r.URL.Path = routePath
	vercelHandler.ServeHTTP(w, r)
}
