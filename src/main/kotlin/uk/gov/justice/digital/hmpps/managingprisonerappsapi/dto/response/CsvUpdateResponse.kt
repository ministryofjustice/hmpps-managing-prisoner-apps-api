package uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response

data class CsvRowSuccess(
  val appTypeId: Long,
  val establishmentId: String,
  val departmentSlug: String?,
  val message: String,
)

data class CsvRowFailure(
  val appTypeId: Long?,
  val establishmentId: String?,
  val departmentSlug: String?,
  val message: String,
)

data class CsvUpdateResponse(
  val successes: List<CsvRowSuccess> = emptyList(),
  val failures: List<CsvRowFailure> = emptyList(),
) {
  override fun toString(): String = buildString {
    appendLine("CSV Update Summary")
    appendLine("successes=${successes.size}, failures=${failures.size}")

    if (successes.isNotEmpty()) {
      appendLine("***Success rows:******")
      appendLine(
        successes.joinToString("\n") {
          "  - appTypeId=${it.appTypeId}, departmentSlug=${it.departmentSlug}, message=${it.message}"
        },
      )
      appendLine("********************")
    }

    if (failures.isNotEmpty()) {
      appendLine("****Failure rows:******")
      appendLine(
        failures.joinToString("\n") {
          "  - appTypeId=${it.appTypeId ?: "n/a"}, departmentSlug=${it.departmentSlug}, message=${it.message}"
        },
      )
      appendLine("********************")
    }
  }.trimEnd()
}
