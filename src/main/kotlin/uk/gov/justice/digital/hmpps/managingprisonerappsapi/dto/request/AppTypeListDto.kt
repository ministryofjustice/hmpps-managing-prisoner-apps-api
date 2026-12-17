package uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request

data class AppTypeListDto(
  val rowNumber: Int,
  val appTypeId: Long,
  val enableAppType: Boolean,
  val departmentSlug: String?,
  val updated: Boolean,
)
