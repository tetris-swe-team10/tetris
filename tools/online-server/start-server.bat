@echo off
setlocal
cd /d "%~dp0"
java -cp "lib/*" com.team10.tetris.server.ServerMain %*
