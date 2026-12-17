package uk.gov.justice.digital.hmpps.managingprisonerappsapi.service

import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request.AppTypeListDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request.EstablishmentApplicationTypeRequestDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.ApplicationGroupResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.CsvUpdateResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.EstablishmentApplicationTypeResponseDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.EstablishmentApplicationType
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.EstablishmentApplicationTypeView

interface EstablishmentApplicationTypeService {

  fun getAllApplicationTypesByEstablishment(staffId: String): List<EstablishmentApplicationTypeResponseDto>

  fun getActiveApplicationTypesByStaffId(staffId: String): List<ApplicationGroupResponse>

  fun getActiveApplicationTypesByPrisonerId(prisonerId: String): List<ApplicationGroupResponse>

  fun saveEstablishmentApplicationTypes(staffId: String, establishmentApplicationTypeRequestDtoList: List<EstablishmentApplicationTypeRequestDto>): List<EstablishmentApplicationTypeResponseDto>

  fun findApplicationTypeForEstablishment(establishmentId: String, applicationTypeId: Long): EstablishmentApplicationTypeView

  fun findDefaultApplicationTypeForEstablishment(establishmentId: String, applicationTypeId: Long): EstablishmentApplicationType?

  fun uploadDataFromCSV(appTypeList: List<AppTypeListDto>, establishmentId: String, establishmentName: String?, dryRun: Boolean): CsvUpdateResponse
}
