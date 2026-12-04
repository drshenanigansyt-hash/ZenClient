@echo off
rem Opens the ZenClient Companion window next to the game (needs the Companion module on, in Utility).
start "" /b powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%~dp0ZenClient Companion.ps1"
