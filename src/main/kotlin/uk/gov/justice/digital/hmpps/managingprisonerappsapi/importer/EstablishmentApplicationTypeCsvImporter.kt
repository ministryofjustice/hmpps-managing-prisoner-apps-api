package uk.gov.justice.digital.hmpps.managingprisonerappsapi.importer

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.dto.response.CsvUpdateResponse
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.service.EstablishmentApplicationTypeService
import java.nio.file.Files
import java.nio.file.Path

/**
 * One-off CSV import into establishment_application_type. Only active with the `importer` profile.
 * Expected columns: application_type_id, establishment_id, active, department_slug.
 * Upsert key: (establishment_id, application_type_id).
 */

@Component
@Profile("importer")
class EstablishmentApplicationTypeCsvImporter(
  @Value("\${import.file:}") private val file: String,
  @Value("\${import.dry-run:false}") private val dryRun: Boolean,
  @Value("\${import.establishment-id:}") private val establishmentId: String,
  @Value("\${import.establishment-name:}") private val establishmentName: String,
  private val csvParser: CSVParser,
  private val establishmentApplicationTypeService: EstablishmentApplicationTypeService,
) : ApplicationRunner {

  override fun run(args: ApplicationArguments) {
    require(file.isNotBlank()) { "--import.file is required" }
    require(establishmentId.isNotBlank()) { "--import.establishment-id is required" }
    val path = Path.of(file)
    require(Files.isRegularFile(path)) { "CSV file not found: $file" }

    log.info(
      "Starting establishment_application_type import from {} (establishmentId={}, establishmentName={}, dryRun={})",
      file,
      establishmentId,
      establishmentName.ifBlank { "<not provided>" },
      dryRun,
    )

    val appTypesToUpdate = path.toFile().bufferedReader().use(csvParser::parse)

    val csvUpdateResponse: CsvUpdateResponse =
      establishmentApplicationTypeService.uploadDataFromCSV(appTypesToUpdate, establishmentId, establishmentName, dryRun)

    log.info("{}", csvUpdateResponse)
    log.info("CSV parse complete: {} rows to be Updated", appTypesToUpdate.size)
  }

  private companion object {
    private val log = LoggerFactory.getLogger(EstablishmentApplicationTypeCsvImporter::class.java)
  }
}
