package uk.gov.justice.digital.hmpps.managingprisonerappsapi.importer

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request.AppTypeListDto
import java.io.Reader

@Component
class CSVParser {
  fun parse(reader: Reader): List<AppTypeListDto> {
    val lines = reader.readLines().filter { it.isNotBlank() }
    require(lines.isNotEmpty()) { "CSV file is empty" }

    val headerColumns = parseCsvLine(lines.first())
    val headerIndex = headerColumns.mapIndexed { index, column -> column.trim().lowercase() to index }.toMap()
    val requiredColumns = listOf("enable_apptype", "apptypeid", "department_slug", "updated")
    val missing = requiredColumns.filterNot { headerIndex.containsKey(it) }
    require(missing.isEmpty()) { "Missing required CSV columns: ${missing.joinToString(", ")}" }

    val updatedIndex = headerIndex.getValue("updated")
    val appTypeIdIndex = headerIndex.getValue("apptypeid")
    val enableAppTypeIndex = headerIndex.getValue("enable_apptype")
    val departmentSlugIndex = headerIndex.getValue("department_slug")

    return lines
      .drop(1)
      .mapIndexedNotNull { lineOffset, line ->
        val rowNumber = lineOffset + 2
        val columns = parseCsvLine(line)

        val updated = parseUpdated(columns.getColumnValue(updatedIndex), rowNumber)
        if (!updated) return@mapIndexedNotNull null

        val appTypeId = columns.getColumnValue(appTypeIdIndex).toLongOrNull()
          ?: throw IllegalArgumentException("row $rowNumber: apptypeid must be a number")

        val enableAppType = parseEnableAppType(columns.getColumnValue(enableAppTypeIndex), rowNumber)
        val departmentSlug = columns.getColumnValue(departmentSlugIndex).ifBlank { null }

        AppTypeListDto(
          rowNumber = rowNumber,
          appTypeId = appTypeId,
          enableAppType = enableAppType,
          departmentSlug = departmentSlug,
          updated = true,
        )
      }
  }

  private fun parseEnableAppType(value: String, rowNumber: Int): Boolean = when (value.trim().lowercase()) {
    "yes", "y", "true" -> true
    "no", "n", "false" -> false
    else -> throw IllegalArgumentException("row $rowNumber: Enable_AppType must be Yes/No")
  }

  private fun parseUpdated(value: String, rowNumber: Int): Boolean = when (value.trim().lowercase()) {
    "yes", "y", "true" -> true
    "no", "n", "false", "" -> false
    else -> throw IllegalArgumentException("row $rowNumber: updated must be Yes/No")
  }

  private fun List<String>.getColumnValue(index: Int): String = if (index < size) this[index].trim() else ""

  private fun parseCsvLine(line: String): List<String> {
    val fields = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0

    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
          current.append('"')
          i++
        }
        ch == '"' -> inQuotes = !inQuotes
        ch == ',' && !inQuotes -> {
          fields.add(current.toString())
          current.setLength(0)
        }
        else -> current.append(ch)
      }
      i++
    }

    require(!inQuotes) { "Invalid CSV line with unclosed quote: $line" }
    fields.add(current.toString())
    return fields
  }
}
