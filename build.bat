@echo off
chcp 65001 >nul
call gradlew.bat build
if errorlevel 1 (echo ОШИБКА - скопируй текст выше и отправь в чат) else (echo ГОТОВО - мод лежит в build\libs\dndmod-13.0.0.jar)
pause
