# StudyCircle

A full-stack student collaboration platform built with React + TypeScript and Java 17 + Spring Boot.

## Features
- JWT registration/login and profile endpoint
- Create, browse, join and manage study groups
- Group chat with persisted messages and WebSocket broadcast
- Resource upload, listing, search and download
- Study session creation and participation
- Notifications
- Search groups/resources
- H2 local database by default; PostgreSQL profile for Render
- Render deployment configuration (no Docker)

## Requirements
- Java 17+
- Maven 3.9+
- Node.js 20+ and npm
- Internet connection for the first dependency installation

## Run on Windows
1. Extract the ZIP.
2. Open the extracted `StudyCircle` folder in VS Code.
3. Double-click `start-studycircle.bat`, or run it from CMD.
4. Wait for backend and frontend terminals to start.
5. Open http://localhost:5173

The script starts Spring Boot on port 8080 and Vite on port 5173. It installs frontend dependencies on first run.

## Default local setup
- H2 file database: `./data/studycircle`
- API: `http://localhost:8080/api`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- WebSocket endpoint: `ws://localhost:8080/ws`
- H2 console: `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:file:./data/studycircle`, user `sa`, blank password)

Create a user through the registration page. There is no hard-coded production account.

## Environment variables
Backend:
- `PORT` (default 8080)
- `JWT_SECRET` (development fallback is provided; set a random secret of at least 32 characters in production)
- `DB_URL` (defaults to local H2)
- `DB_USERNAME` (defaults to `sa`)
- `DB_PASSWORD` (defaults to blank)
- `UPLOAD_DIR` (defaults to `uploads`)

Frontend:
- `VITE_API_URL` (defaults to `http://localhost:8080/api`)

## Render deployment
1. Push this project to GitHub.
2. Create a Render PostgreSQL database.
3. Create a Render Web Service for `backend`.
   - Runtime: Java
   - Build command: `mvn clean package -DskipTests`
   - Start command: `java -jar target/studycircle-1.0.0.jar`
   - Set `DB_URL` to Render's **internal database URL** in JDBC format: `jdbc:postgresql://HOST:5432/DATABASE`
   - Set `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `PORT` (Render supplies PORT).
   - Set `SPRING_PROFILES_ACTIVE=prod`
4. Create a Render Static Site for `frontend`.
   - Build command: `npm install && npm run build`
   - Publish directory: `dist`
   - Set `VITE_API_URL` to `https://YOUR-BACKEND.onrender.com/api`
5. Configure backend CORS with `APP_CORS_ORIGINS` set to your deployed frontend origin.

Important: Render's local filesystem is ephemeral. This starter stores uploads locally for development. For production file persistence, configure an object-storage provider (such as Cloudinary or S3-compatible storage) before accepting important user uploads. Do not assume local uploads survive redeploys.

## Notes
- This is a working portfolio starter, not a security-audited commercial product.
- WebSocket endpoint is enabled for development. Before public production use, add authenticated WebSocket handshake authorization and per-group membership authorization.
- Change the development JWT secret before deployment.
- Never commit real passwords, tokens or `.env` files.
