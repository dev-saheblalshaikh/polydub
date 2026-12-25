@echo off
where mvn >nul 2>nul
if errorlevel 1 (
  echo Maven is required to run this wrapper.
  exit /b 1
)
mvn %*
