Build Instructions for JJPv
===========================

Prerequisites:
- JDK 21
- Maven

Building and Packaging:
1. Open a command prompt in the project root directory.
2. Run the deployment script:
   deploy\package_app.bat

   This script will:
   - Run 'mvn clean package' to build the project.
   - Use 'jpackage' to create a self-contained application image.

3. The executable will be available at:
   deploy\output\JJPv\JJPv.exe

Legacy Notes:
- The old launch4j configuration is deprecated in favor of jpackage.

Database (Optional):
- To enable the Long Term Cache (LTC), verify the PostgreSQL connection settings in `src/main/java/priv/mtj/jjpv/ImageThreader.java`.
- Initialize the database using the script: `deploy/db_init.sql`.

Concrete postgres commands:
psql -U postgres -c "CREATE USER ltc WITH PASSWORD 'ltc';"
psql -U postgres -c "CREATE DATABASE ltc OWNER ltc;"
psql -U postgres -d ltc -f deploy\db_init.sql
