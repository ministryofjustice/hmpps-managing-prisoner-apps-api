# DepartMapper.kt
# =============================
This app is used to generate sql for onboarding a new prison.

## Steps to generate sql for Onboarding new Prison
1. Create a copy of the src/main/resources/dataconfig/xlsx/Ref-Apptype-Department-Mapper.xlsm in your file system
   and name the file as 'Apptype-Department-Mapper.xlsm'
2. In dev.env set the file path as MAPPING_FILE_PATH=/Your_folder_path/apptype-mapper/Apptype-Department-Mapper.xlsm
3. Execute the sql in sheet 2 to get the latest data from Live DB and paste the data into the spreadsheet.
4. If it is a new establishment, remove the values in column 'ESTABLISHMENT' and set the values for establishmentId & establishmentName in the Kotlin file. 
5. Run DepartmentMapper.kt

The sql will be generated in the output folder and will be in format AppType-Mapper-ESTABLISHMENT_ID.sql
The full set of sql will be wrapped in a transaction and will be rolled back by default.
The output data that will be inserted into DB will be output when you run the sql using DBeaver 'Execute Sql Script' button.
For actual running replace the 'rollback' statement with 'commit' and run the sql in any database client.
# =================================================================================================================================================

# Note
To keep the master data in sync, run the sql's in all environments.
