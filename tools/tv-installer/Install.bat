@echo off
rem Starts install.ps1 without changing the PC's PowerShell script policy.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
