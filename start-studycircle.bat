
@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>nul || (echo Java 17+ is required.& pause& exit /b 1)
where mvn >nul 2>nul || (echo Maven is required.& pause& exit /b 1)
where node >nul 2>nul || (echo Node.js 20+ is required.& pause& exit /b 1)
where npm >nul 2>nul || (echo npm is required.& pause& exit /b 1)

if not exist "frontend\node_modules" (
    echo Installing frontend dependencies...
    cd frontend
    call npm.cmd install
    if errorlevel 1 (echo Installation failed.& pause& exit /b 1)
    cd ..
)

if not exist "backend\data" mkdir "backend\data"

echo Starting StudyCircle backend...
start "StudyCircle Backend" cmd /k "cd /d ""%~dp0backend"" && set PORT=8087 && mvn spring-boot:run"

timeout /t 5 /nobreak >nul

echo Starting StudyCircle frontend...
start "StudyCircle Frontend" cmd /k "cd /d ""%~dp0frontend"" && npm.cmd run dev -- --host 0.0.0.0 --port 5174 --strictPort"

echo.
echo StudyCircle is starting.
echo Frontend: http://localhost:5174
echo Backend:  http://localhost:8087
echo API:      http://localhost:8087/api
echo Swagger:  http://localhost:8087/swagger-ui/index.html
echo Keep both terminal windows open.
pause
