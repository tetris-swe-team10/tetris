@echo off
setlocal
cd /d "%~dp0"
if defined JAVA_HOME (
  "%JAVA_HOME%\bin\java.exe" -cp "lib/*" com.team10.tetris.server.ServerMain %*
) else (
  java -cp "lib/*" com.team10.tetris.server.ServerMain %*
)
