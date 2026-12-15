@echo off
setlocal
set "WRAPPER_JAR=%~dp0.mvn\wrapper\maven-wrapper.jar"
if exist "%WRAPPER_JAR%" (
    java -jar "%WRAPPER_JAR%" %*
    exit /b %ERRORLEVEL%
)
where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
    mvn %*
    exit /b %ERRORLEVEL%
)
set "CACHED_MVN=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd"
if exist "%CACHED_MVN%" (
    call "%CACHED_MVN%" %*
    exit /b %ERRORLEVEL%
)
echo Maven not found on PATH and wrapper jar is missing.
exit /b 1
