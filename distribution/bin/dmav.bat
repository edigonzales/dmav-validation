@echo off
setlocal EnableExtensions DisableDelayedExpansion
set "DMAV_HOME=%~dp0.."
set "JAVA_EXE=java.exe"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME:"=%\bin\java.exe"
if exist "%DMAV_HOME%\runtime\bin\java.exe" set "JAVA_EXE=%DMAV_HOME%\runtime\bin\java.exe"
"%JAVA_EXE%" "-Ddmav.home=%DMAV_HOME%" -cp "%DMAV_HOME%\lib\*;%DMAV_HOME%\validator\lib\*" guru.interlis.dmav.Main %*
exit /b %ERRORLEVEL%
