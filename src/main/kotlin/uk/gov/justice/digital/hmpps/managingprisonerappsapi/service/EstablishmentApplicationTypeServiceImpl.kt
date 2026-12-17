package uk.gov.justice.digital.hmpps.managingprisonerappsapi.service

import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.interceptor.TransactionAspectSupport
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request.AppTypeListDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.request.EstablishmentApplicationTypeRequestDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.ApplicationGroupResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.ApplicationTypeResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.CsvRowFailure
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.CsvRowSuccess
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.CsvUpdateResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.EstablishmentApplicationTypeResponseDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.EstablishmentDto
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.exceptions.ApiException
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.ApplicationType
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.Establishment
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.EstablishmentApplicationType
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.EstablishmentApplicationTypeView
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.model.Prisoner
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.repository.EstablishmentApplicationTypeRepository
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.repository.EstablishmentRepository

@Service
class EstablishmentApplicationTypeServiceImpl(
  private val staffService: StaffService,
  private val establishmentService: EstablishmentService,
  private val prisonerService: PrisonerService,
  private val establishmentRepository: EstablishmentRepository,
  private val establishmentApplicationTypeRepository: EstablishmentApplicationTypeRepository,
) : EstablishmentApplicationTypeService {

  companion object {
    private val logger = LoggerFactory.getLogger(EstablishmentApplicationTypeServiceImpl::class.java)
  }

  override fun getActiveApplicationTypesByStaffId(staffId: String): List<ApplicationGroupResponse> {
    val staff = staffService.getStaffById(staffId).orElseThrow {
      ApiException("No staff with id $staffId", HttpStatus.FORBIDDEN)
    }
    establishmentRepository.findById(staff.establishmentId).orElseThrow {
      ApiException("Establishment: ${staff.establishmentId} not enabled", HttpStatus.FORBIDDEN)
    }
    return getActiveApplicationTypesByEstablishmentId(staff.establishmentId, false)
  }

  override fun getActiveApplicationTypesByPrisonerId(prisonerId: String): List<ApplicationGroupResponse> {
    val prisoner = validatePrisoner(prisonerId)
    validateEstablishment(prisoner.establishmentId!!)
    return getActiveApplicationTypesByEstablishmentId(prisoner.establishmentId, true)
  }

  override fun getAllApplicationTypesByEstablishment(staffId: String): List<EstablishmentApplicationTypeResponseDto> {
    val staff = staffService.getStaffById(staffId).orElseThrow {
      ApiException("No staff with id $staffId", HttpStatus.FORBIDDEN)
    }
    establishmentRepository.findById(staff.establishmentId).orElseThrow {
      ApiException("Establishment: ${staff.establishmentId} not enabled", HttpStatus.FORBIDDEN)
    }

    return establishmentApplicationTypeRepository
      .findByEstablishmentId(
        staff.establishmentId,
        Sort.by(
          Sort.Order.asc("applicationType.applicationGroup.id"),
          Sort.Order.asc("applicationType.name"),
        ),
      )
      .mapNotNull { it.toResponseDtoOrNull() }
  }

  override fun findApplicationTypeForEstablishment(
    establishmentId: String,
    applicationTypeId: Long,
  ): EstablishmentApplicationTypeView = establishmentApplicationTypeRepository.findApplicationTypeForEstablishment(establishmentId, applicationTypeId)

  override fun findDefaultApplicationTypeForEstablishment(
    establishmentId: String,
    applicationTypeId: Long,
  ): EstablishmentApplicationType = establishmentApplicationTypeRepository.findByEstablishmentIdAndApplicationTypeId(establishmentId, applicationTypeId)

  private fun updateEstablishmentApplicationType(
    establishmentId: String,
    applicationTypeId: Int,
    departmentSlug: String,
    active: Boolean,
  ): String {
    val existing: EstablishmentApplicationType
    try {
      existing = establishmentApplicationTypeRepository.findByEstablishmentIdAndApplicationTypeId(
        establishmentId,
        applicationTypeId.toLong(),
      )
    } catch (e: Exception) {
      logger.error("AppType $applicationTypeId not found for establishment $establishmentId")
      throw ApiException(
        "AppType $applicationTypeId not found for establishment $establishmentId",
        HttpStatus.NOT_FOUND,
      )
    }
    establishmentApplicationTypeRepository.save(
      existing.copy(
        departmentSlug = departmentSlug,
        active = active,
        lastModifiedBy = "System",
        lastModifiedDate = java.time.LocalDateTime.now(),
      ),
    )
    return "Successfully updated"
  }

  override fun saveEstablishmentApplicationTypes(
    staffId: String,
    establishmentApplicationTypeRequestDtoList: List<EstablishmentApplicationTypeRequestDto>,
  ): List<EstablishmentApplicationTypeResponseDto> {
    val staff = staffService.getStaffById(staffId).orElseThrow {
      ApiException("No staff with id", HttpStatus.FORBIDDEN)
    }
    val establishment = establishmentRepository.findById(staff.establishmentId).orElseThrow {
      ApiException("Establishment not enabled", HttpStatus.FORBIDDEN)
    }
    validateEstablishment(establishmentApplicationTypeRequestDtoList.first().establishmentId)

    if (establishment.id != establishmentApplicationTypeRequestDtoList.first().establishmentId) {
      throw ApiException("Staff does not belong to establishment", HttpStatus.FORBIDDEN)
    }

    var savedList: MutableList<EstablishmentApplicationTypeResponseDto> = mutableListOf()
    for (establishmentApplicationTypeRequestDto in establishmentApplicationTypeRequestDtoList) {
      val existing = establishmentApplicationTypeRepository.findById(establishmentApplicationTypeRequestDto.id)
        .orElseThrow {
          ApiException(
            "Application type with id ${establishmentApplicationTypeRequestDto.id} not found",
            HttpStatus.NOT_FOUND,
          )
        }

      val saved = establishmentApplicationTypeRepository.save(
        existing.copy(
          active = establishmentApplicationTypeRequestDto.active,
          departmentSlug = establishmentApplicationTypeRequestDto.departmentSlug,
          lastModifiedBy = staffId,
          lastModifiedDate = java.time.LocalDateTime.now(),
        ),
      )
      savedList.add(saved.toResponseDto())
    }
    return savedList
  }

  @Transactional
  override fun uploadDataFromCSV(
    appTypeList: List<AppTypeListDto>,
    establishmentId: String,
    establishmentName: String?,
    dryRun: Boolean,
  ): CsvUpdateResponse {
    var successMessage = mutableListOf<CsvRowSuccess>()
    var failureMessage = mutableListOf<CsvRowFailure>()
    var newEstablishment: Boolean = false

    logger.info(
      "Starting establishment_application_type import from CSV (establishmentId={}, establishmentName={}, dryRun={}), rows {}",
      establishmentId,
      establishmentName?.ifBlank { "<not provided>" },
      dryRun,
      appTypeList.size,
    )

    // Check Establishment
    var establishment: Establishment? = null

    establishment = establishmentRepository.findById(establishmentId).orElse(null)
    if (establishment == null) {
      newEstablishment = true
      if (establishmentName.isNullOrBlank() || establishmentId.isEmpty()) {
        failureMessage.add(
          CsvRowFailure(
            appTypeId = null,
            establishmentId = null,
            departmentSlug = null,
            message = "Establishment id and Establishment Name should be provided",
          ),
        )
        return CsvUpdateResponse(
          successes = successMessage,
          failures = failureMessage,
        )
      }
    }

    for (appType in appTypeList) {
      if (!newEstablishment) {
        // Update ESTABLISHMENT_APPLICATION_TYPE

        try {
          val result = updateEstablishmentApplicationType(
            establishmentId,
            appType.appTypeId.toInt(),
            appType.departmentSlug ?: "",
            appType.enableAppType,
          )
          successMessage.add(CsvRowSuccess(appType.appTypeId, establishmentId, appType.departmentSlug, result))
        } catch (e: ApiException) {
          failureMessage.add(
            CsvRowFailure(
              appTypeId = appType.appTypeId,
              establishmentId = establishmentId,
              departmentSlug = appType.departmentSlug,
              message = e.message ?: "Unknown error",
            ),
          )
        }

        if (!appType.departmentSlug.isNullOrBlank()) {
          // Check if this department is currently active for the establishment. If not, set it to active in Department Service
        }
      }
    }
    if (dryRun) {
      TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()
    }
    return CsvUpdateResponse(
      successes = successMessage,
      failures = failureMessage,
    )
  }

  private fun EstablishmentApplicationType.toResponseDto(): EstablishmentApplicationTypeResponseDto = toResponseDtoOrNull()
    ?: error("ApplicationType ${applicationType.id} has no applicationGroup")

  private fun EstablishmentApplicationType.toResponseDtoOrNull(): EstablishmentApplicationTypeResponseDto? {
    val group = applicationType.applicationGroup ?: return null
    return EstablishmentApplicationTypeResponseDto(
      id = id!!,
      establishmentId = establishment.id,
      departmentSlug = departmentSlug,
      active = active,
      applicationGroupResponse = ApplicationGroupResponse(
        id = group.id,
        name = group.name,
        appTypes = listOf(
          applicationType.toResponseDto(
            count = null,
          ),
        ),
      ),
    )
  }

  private fun getActiveApplicationTypesByEstablishmentId(
    establishmentId: String,
    forPrisoner: Boolean,
  ): List<ApplicationGroupResponse> {
    var configuredAppTypes: List<EstablishmentApplicationType> = listOf()

    if (forPrisoner) {
      configuredAppTypes = establishmentApplicationTypeRepository.findActiveTypesWithDepartmentForEstablishment(
        establishmentId,
        Sort.by(Sort.Order.asc("applicationType.applicationGroup.id"), Sort.Order.asc("applicationType.name")),
      )
    } else {
      configuredAppTypes = establishmentApplicationTypeRepository.findByEstablishmentIdAndActive(
        establishmentId,
        true,
        Sort.by(Sort.Order.asc("applicationType.applicationGroup.id"), Sort.Order.asc("applicationType.name")),
      )
    }

    val typesByGroup = configuredAppTypes
      .mapNotNull { configuredType -> configuredType.applicationType.applicationGroup?.let { it to configuredType.applicationType } }
      .groupBy({ it.first }, { it.second })

    return typesByGroup.map { (appGroup, appTypes) ->
      ApplicationGroupResponse(
        id = appGroup.id,
        name = appGroup.name,
        appTypes = appTypes.map { type ->
          type.toResponseDto(
            count = null,
          )
        },
      )
    }
  }

  private fun ApplicationType.toResponseDto(count: Long? = null) = ApplicationTypeResponse(
    id = id,
    name = name,
    genericType = genericType,
    genericForm = genericForm,
    logDetailRequired = logDetailRequired,
    count = count,
  )

  private fun validateEstablishment(establishmentId: String): EstablishmentDto = establishmentService.getEstablishmentById(establishmentId).orElseThrow {
    ApiException("Establishment with id $establishmentId not onboarded", HttpStatus.FORBIDDEN)
  }

  private fun validatePrisoner(prisonerId: String): Prisoner {
    val prisoner = prisonerService.getPrisonerById(prisonerId).orElseThrow {
      ApiException("Prison with id $prisonerId not found", HttpStatus.NOT_FOUND)
    }
    return prisoner
  }
}
