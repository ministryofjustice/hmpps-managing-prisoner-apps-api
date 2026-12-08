package uk.gov.justice.digital.hmpps.managingprisonerappsapi.config

import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.exceptions.ApiException
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.resource.sar.SarAttachmentResource
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse

@RestControllerAdvice(assignableTypes = [SarAttachmentResource::class])
@Order(Ordered.HIGHEST_PRECEDENCE)
class SarAttachmentExceptionHandler {

  @ExceptionHandler(Exception::class)
  fun handleException(e: Exception, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
    val status = when (e) {
      is ApiException -> e.status
      is org.springframework.security.access.AccessDeniedException,
      is java.nio.file.AccessDeniedException,
      is kotlin.io.AccessDeniedException,
      -> HttpStatus.FORBIDDEN
      is org.springframework.web.reactive.function.client.WebClientResponseException.NotFound,
      -> HttpStatus.NOT_FOUND
      is org.springframework.web.reactive.function.client.WebClientResponseException.Unauthorized,
      -> HttpStatus.UNAUTHORIZED
      is org.springframework.web.reactive.function.client.WebClientResponseException.BadRequest,
      -> HttpStatus.BAD_REQUEST
      else -> HttpStatus.INTERNAL_SERVER_ERROR
    }
    log.error(
      "Document API error - SAR attachment request {} {} failed with status {}",
      request.method,
      request.requestURI,
      status.value(),
      e,
    )
    return ResponseEntity
      .status(status)
      .contentType(MediaType.APPLICATION_JSON)
      .body(
        ErrorResponse(
          status = status,
          userMessage = "Unexpected error: ${e.message}",
          developerMessage = e.message,
        ),
      )
  }

  private companion object {
    private val log = LoggerFactory.getLogger(SarAttachmentExceptionHandler::class.java)
  }
}
