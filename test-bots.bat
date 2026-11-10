@echo off
rem Builds the project, then runs the bot tester. Every option is passed on, e.g.:
rem   test-bots.bat --bots mybot --suite        (see README_BOTS.md, or test-bots.bat --help)
cd /d "%~dp0"
call build.bat > nul || exit /b 1
java -cp godot\engine\leduc-holdem.jar testing.BotTester %*
