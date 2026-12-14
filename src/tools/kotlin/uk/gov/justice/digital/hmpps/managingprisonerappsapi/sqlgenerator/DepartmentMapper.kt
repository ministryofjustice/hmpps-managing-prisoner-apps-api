package uk.gov.justice.digital.hmpps.managingprisonerappsapi.sqlgenerator

import com.fasterxml.uuid.Generators
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.slf4j.LoggerFactory
import java.io.File
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.LocalDateTime
import kotlin.use

/*
 * DepartmentMapper.kt
 *
 * Set the MAPPING_FILE_PATH in dev.env to the path of the Excel file containing the mappings.
 *
*/
// ****************************************************
private var establishmentId: String = ""
private var establishmentName: String = ""
// ***************************************************

private const val OUTPUT_DIR_PATH = "output/sqlgenerator"
private const val SHEET_INDEX = 0
private val logger = LoggerFactory.getLogger("DepartmentMapper")

var establishmentAppTypeDepartmentMappings: List<AppTypeDepartmentMappingConfig> = emptyList()
private val sqlStatements = mutableListOf<String>()

fun main(args: Array<String>) {
  val mappingFilePath = getEnv("MAPPING_FILE_PATH")?.trim().orEmpty()
  writeToFile(mappingFilePath)
  if (mappingFilePath.isBlank()) {
    logger.error("MAPPING_FILE_PATH is not set. Please set it in dev.env or environment variables.")
    return
  }
  establishmentAppTypeDepartmentMappings = loadAppTypeDepartmentMappings(mappingFilePath, SHEET_INDEX)

  val excelEstablishmentIds = establishmentAppTypeDepartmentMappings
    .map { it.establishmentId.trim() }
    .filter { it.isNotBlank() }
    .distinct()

  val configuredId = establishmentId.trim().takeIf { it.isNotBlank() }

  establishmentId = when {
    excelEstablishmentIds.size > 1 -> {
      logger.error("Multiple Establishment Ids found in mapping file: {}", excelEstablishmentIds)
      return
    }

    excelEstablishmentIds.isNotEmpty() -> excelEstablishmentIds.first()
    configuredId != null -> configuredId
    else -> {
      logger.error("Establishment Id not found. Please check the mapping file or set ESTABLISHMENT_ID.")
      return
    }
  }
  writeToFile(mappingFilePath)
  logger.info("Loaded {} mappings from {}", establishmentAppTypeDepartmentMappings.size, mappingFilePath)
  var existingEstablishment = isExistingEstablishment(establishmentId)

  sqlStatements.add("begin;")

  if (!existingEstablishment) {
    if (establishmentName.isBlank()) {
      logger.error("Establishment Name is not set. Set the ESTABLISHMENT_NAME variable.")
      return
    }
    createEstablishment(establishmentId, establishmentName)
  }

  if (!existingEstablishment) {
    logger.info("Create new establishment_departments mapping for $establishmentId.")
    createEstablishmentDepartment(establishmentId)

    logger.info("Create new establishment_application_type mapping for $establishmentId.")
    createEstablishmentApplicationTypes(establishmentAppTypeDepartmentMappings)
  }

  logger.info("Proceeding to update mappings for Establishment $establishmentId")
  updateForEstablishmentAppTypesAndDepartments(establishmentAppTypeDepartmentMappings)

  sqlStatements.add("rollback;")
  writeToFile(mappingFilePath)
}

private fun createEstablishment(establishmentId: String, establishmentName: String) {
  var exists: Boolean = false
  logger.info("Creating new establishment - $establishmentName")

  val sql = """
        INSERT INTO establishment (id, name, default_departments) VALUES ('$establishmentId', '$establishmentName', false);
  """.trimIndent()
  logger.debug(sql)
  sqlStatements.add(sql)
  sqlStatements.add("-- title: $establishmentName")
  sqlStatements.add("select * from establishment where id = '$establishmentId';")
  sqlStatements.add("")
}

private fun updateForEstablishmentAppTypesAndDepartments(mappings: List<AppTypeDepartmentMappingConfig>) {
  val appTypeList = updateEstablishmentAppTypes(mappings)
  updateEstablishmentDepartments(mappings)
  generateOutputSql(appTypeList)
}

private fun updateEstablishmentAppTypes(mappings: List<AppTypeDepartmentMappingConfig>): List<Int> {
  var appTypeList = mutableListOf<Int>()
  val localDateTime = LocalDateTime.now()
  logger.info("Updating establishment_application_type mapping for $establishmentId")
  var count = 0

  sqlStatements.add("")
  for (mapping in mappings) {
    if (mapping.updated.lowercase() == "yes") {
      val active = if (mapping.active == "Yes") true else false
      logger.info("Updating appTypeId ${mapping.appTypeId} to active=$active}")
      appTypeList.add(mapping.appTypeId)
      val sql = """
            update establishment_application_type set active = $active, department_slug = '${mapping.departmentSlug}', last_modified_date = '$localDateTime'
            where establishment_id = '$establishmentId' and application_type_id = ${mapping.appTypeId}; 
      """.trimIndent()
      sqlStatements.add(sql)
      count++
    }
  }
  sqlStatements.add("")
  logger.info("Updated $count establishment_application_type mappings for $establishmentId")
  return appTypeList
}

private fun updateEstablishmentDepartments(mappings: List<AppTypeDepartmentMappingConfig>) {
  logger.info("Updating establishment_departments mapping for $establishmentId")
  sqlStatements.add("")
  var count = 0

  for (mapping in mappings) {
    if (mapping.updated.lowercase() == "yes") {
      val active = if (mapping.active == "Yes") true else false
      val sql2 = """
            update establishment_departments set active = $active where  department_id = 
            (select id from department d where d.slug = '${mapping.departmentSlug}') and  establishment_id = '$establishmentId'; 
      """.trimIndent()
      sqlStatements.add(sql2)
      count++
    }
  }
  sqlStatements.add("")
  logger.info("Updated $count establishment_departments mappings for $establishmentId")
}

private fun createEstablishmentApplicationTypes(mappings: List<AppTypeDepartmentMappingConfig>) {
  logger.info("Creating establishment_application_type mapping for $establishmentId with ${mappings.size} mappings.")
  val localDateTime = LocalDateTime.now()
  sqlStatements.add("")
  for (mapping in mappings) {
    val sql = """
            insert into establishment_application_type (id, establishment_id, application_type_id, active, created_date, last_modified_date, created_by, last_modified_by, department_slug)
            values ('${generateUUID()}', '$establishmentId', ${mapping.appTypeId}, false, '$localDateTime', '$localDateTime', 'system', 'system', '${mapping.departmentSlug}');
    """.trimIndent()
    sqlStatements.add(sql)
  }
  sqlStatements.add("")
}

private fun createEstablishmentDepartment(establishementId: String) {
  val departmentIds = getAllDepartmentIds()
  logger.info("Creating establishment_departments for $establishementId with ${departmentIds.size} departments.")
  for (departmentId in departmentIds) {
    val sql = """
            insert into establishment_departments (id, establishment_id, department_id, active) values ('${generateUUID()}', '$establishementId', '$departmentId', true);
    """.trimIndent()
    sqlStatements.add(sql)
  }
  sqlStatements.add("")
}

private fun isExistingEstablishment(establishmentId: String): Boolean {
  var exists = false
  logger.info("Check DB for $establishmentId")
  val sql = "select * from establishment where id = '$establishmentId'"
  invokeDB(sql) { rs ->
    while (rs.next()) {
      exists = true
      logger.debug("$establishmentId already exists")
    }
  }
  return exists
}

private fun getAllDepartmentIds(): List<String> {
  val departmentIds = mutableListOf<String>()
  val sql = "select id from department"
  invokeDB(sql) { rs ->
    while (rs.next()) {
      departmentIds.add(rs.getString("id"))
    }
  }
  return departmentIds
}

private fun generateOutputSql(appTypeList: List<Int>) {
  val sql1 = """
            --title: Active Departments
            select ed.establishment_id, d.name, ed.active from establishment_departments ed 
            inner join department d on d.id =ed.department_id 
            where ed.establishment_id ='$establishmentId' and ed.active =true
            order by d.name;
  """.trimIndent()
  sqlStatements.add(sql1)
  sqlStatements.add("")

  val sql2 = """
            --title: InActive Departments
            select ed.establishment_id, d.name, ed.active from establishment_departments ed 
            inner join department d on d.id =ed.department_id 
            where ed.establishment_id ='$establishmentId' and ed.active =false
            order by d.name;
  """.trimIndent()
  sqlStatements.add(sql2)
  sqlStatements.add("")

  val sql3 = """
            --title: Active App Types
            select ag.name, at.name, eat.active, eat.department_slug  from establishment_application_type eat 
            inner join application_type at on at.id =eat.application_type_id 
            inner join application_group ag on ag.id=at.application_group_id 
            where eat.establishment_id ='$establishmentId' and eat.active =true
            order by ag."name", at."name";
  """.trimIndent()
  sqlStatements.add(sql3)
  sqlStatements.add("")

  val sql4 = """
            --title: InActive App Types
            select ag.name, at.name, eat.active, eat.department_slug  from establishment_application_type eat 
            inner join application_type at on at.id =eat.application_type_id 
            inner join application_group ag on ag.id=at.application_group_id 
            where eat.establishment_id ='$establishmentId' and eat.active =false
            order by ag."name", at."name";
  """.trimIndent()
  sqlStatements.add(sql4)
  sqlStatements.add("")

  if (appTypeList.isNotEmpty()) {
    val sql5 = """
            --title: Updated Rows
            select eat.establishment_id, eat.application_type_id, ag.name, at.name, eat.active, eat.department_slug from establishment_application_type eat 
            inner join application_type at on at.id =eat.application_type_id 
            inner join application_group ag on ag.id=at.application_group_id 
            where eat.establishment_id ='$establishmentId' and eat.application_type_id in (${appTypeList.joinToString(", ")})
            order by ag."name", at."name";
    """.trimIndent()
    sqlStatements.add(sql5)
    sqlStatements.add("")
  }
}

private fun loadAppTypeDepartmentMappings(
  filePath: String,
  sheetIndex: Int,
): List<AppTypeDepartmentMappingConfig> {
  val formatter = DataFormatter()
  openMappingWorkbook(filePath).use { workbook ->
    val sheet = workbook.getSheetAt(sheetIndex)
    val headerRow = sheet.getRow(sheet.firstRowNum)
      ?: error("Sheet ${sheet.sheetName} does not have a header row")

    val headers = buildMap {
      for (cellIndex in 0 until headerRow.lastCellNum) {
        val header = formatter.formatCellValue(headerRow.getCell(cellIndex))
          .normalizeHeader()
        if (header.isNotEmpty()) {
          put(header, cellIndex)
        }
      }
    }

    fun value(rowIndex: Int, keyAliases: List<String>): String {
      val row = sheet.getRow(rowIndex) ?: return ""
      val index = keyAliases
        .asSequence()
        .map { it.normalizeHeader() }
        .firstNotNullOfOrNull { headers[it] } ?: return ""
      return formatter.formatCellValue(row.getCell(index)).trim()
    }

    val mappings = mutableListOf<AppTypeDepartmentMappingConfig>()
    for (rowIndex in (sheet.firstRowNum + 1)..sheet.lastRowNum) {
      val appTypeIdRaw = value(rowIndex, listOf("apptypeid", "applicationtypeid"))
      if (appTypeIdRaw.isBlank()) continue

      val establishmentId = value(rowIndex, listOf("establishmentid", "establishment"))
      val appType = value(rowIndex, listOf("apptype", "applicationtype"))
      val active = value(rowIndex, listOf("enableapptype", "active")).let {
        it.equals("true", ignoreCase = true) || it == "1" || it.equals("yes", ignoreCase = true)
      }
      val departmentSlug = value(rowIndex, listOf("departmentslug", "slug"))
      val updated = value(rowIndex, listOf("updated"))

      mappings += AppTypeDepartmentMappingConfig(
        establishmentId = establishmentId,
        appType = appType,
        appTypeId = appTypeIdRaw.toDouble().toInt(),
        active = if (active) "Yes" else "No",
        departmentSlug = departmentSlug,
        updated = updated,
      )
    }
    return mappings
  }
}

private fun generateUUID(): String? = Generators.timeBasedEpochGenerator().generate().toString()

private fun invokeDB(sql: String, process: (ResultSet) -> Unit) {
  val dbEndpoint = getEnv("DB_ENDPOINT", "localhost:5432")
  val dbName = getEnv("DB_NAME", "managingapps")
  val dbUser = getEnv("DB_USERNAME", "postgres")
  val dbPassword = getEnv("DB_PASSWORD", "password")
  val url = "jdbc:postgresql://$dbEndpoint/$dbName"

  logger.debug("Connecting to $url as $dbUser")
  DriverManager.getConnection(url, dbUser, dbPassword).use { conn ->
    conn.createStatement().use { stmt ->
      stmt.executeQuery(sql).use { rs ->
        process(rs)
      }
    }
  }
}

private fun openMappingWorkbook(filePath: String): org.apache.poi.ss.usermodel.Workbook {
  val mappingFile = File(filePath)
  if (!mappingFile.exists() || !mappingFile.isFile) {
    logger.error("Mapping file not found at configured path: {}", mappingFile.absolutePath)
    throw IllegalArgumentException("Mapping file not found: ${mappingFile.absolutePath}")
  }
  return WorkbookFactory.create(mappingFile)
}

data class AppTypeDepartmentMappingConfig(
  val establishmentId: String = "",
  val appType: String = "",
  val appTypeId: Int,
  val active: String = "No",
  val departmentSlug: String = "",
  val updated: String = "",
)

private fun String.normalizeHeader(): String = trim()
  .lowercase()
  .replace(Regex("[^a-z0-9]"), "")

private fun writeToFile(mappingFilePath: String) {
  val mappingPathFile = File(mappingFilePath)
  val baseDir = if (mappingPathFile.isDirectory) mappingPathFile else mappingPathFile.parentFile ?: File(".")
  val outputDir = File(baseDir, OUTPUT_DIR_PATH).apply { mkdirs() }
  val file = File(outputDir, "AppType_Mapper-$establishmentId.sql")
  file.writeText(sqlStatements.joinToString("\n"))
  logger.info("SQL written to: ${file.absolutePath}")
}

fun getEnv(key: String, default: String? = null): String? = env[key] ?: default

/** ─── Env loader ───────────────────────
 * Set NEW_ESTABLISHMENT_ID in dev.env
 *
 */
private val env: Map<String, String> by lazy {
  val envMap = System.getenv().toMutableMap()
  val devEnvFile = File("dev.env")
  if (devEnvFile.exists()) {
    devEnvFile.readLines()
      .filter { it.isNotBlank() && !it.startsWith("#") && it.contains("=") }
      .forEach { line ->
        val (key, value) = line.split("=", limit = 2)
        envMap[key.trim()] = value.trim()
      }
    logger.debug("Loaded dev.env from: ${devEnvFile.absolutePath}")
  } else {
    logger.warn("dev.env not found at: ${devEnvFile.absolutePath}")
  }
  envMap
}
