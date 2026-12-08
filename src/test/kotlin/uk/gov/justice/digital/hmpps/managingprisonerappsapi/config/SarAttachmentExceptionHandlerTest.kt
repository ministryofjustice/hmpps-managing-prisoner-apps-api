package uk.gov.justice.digital.hmpps.managingprisonerappsapi.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletRequest
import uk.gov.justice.digital.hmpps.managingprisonerappsapi.exceptions.ApiException
import java.nio.file.AccessDeniedException

class SarAttachmentExceptionHandlerTest {

  private val handler = SarAttachmentExceptionHandler()
  private val request = MockHttpServletRequest("GET", "/subject-access-request/attachments/1")

  @Test
  fun `ApiException uses its own status`() {
    val response = handler.handleException(ApiException("not found", HttpStatus.NOT_FOUND), request)

    assertEquals(HttpStatus.NOT_FOUND, response.statusCode)
    assertEquals(MediaType.APPLICATION_JSON, response.headers.contentType)
    assertEquals("not found", response.body?.developerMessage)
    assertEquals("Unexpected error: not found", response.body?.userMessage)
  }

  @Test
  fun `AccessDeniedException maps to forbidden`() {
    val response = handler.handleException(AccessDeniedException("denied"), request)

    assertEquals(HttpStatus.FORBIDDEN, response.statusCode)
    assertEquals("denied", response.body?.developerMessage)
  }

  @Test
  fun `other exceptions map to internal server error`() {
    val response = handler.handleException(IllegalStateException("boom"), request)

    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.statusCode)
    assertEquals("boom", response.body?.developerMessage)
  }
}
