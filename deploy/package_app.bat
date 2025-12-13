@echo off
echo Building JJPv with Maven...
call mvn clean package
if %errorlevel% neq 0 (
    echo Maven build failed.
    exit /b %errorlevel%
)

echo Creating native package with jpackage...
rmdir /s /q deploy\output
jpackage --name JJPv ^
  --input target ^
  --main-jar jjpv-0.0.1-SNAPSHOT-jar-with-dependencies.jar ^
  --main-class priv.mtj.jjpv.JJPv ^
  --type app-image ^
  --icon deploy\jpview.ico ^
  --dest deploy\output ^
  --java-options "-Djava.library.path=."

echo Done. Output in deploy\output
echo To create an installer, change --type app-image to --type exe and add --win-menu --win-shortcut
