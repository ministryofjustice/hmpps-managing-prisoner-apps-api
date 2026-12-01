package uk.gov.justice.digital.hmpps.managingprisonerappsapi.service.integration.client

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.time.Duration

class DocumentApiClientTest {

  private lateinit var webClient: WebClient
  private lateinit var requestHeadersUriSpec: WebClient.RequestHeadersUriSpec<*>
  private lateinit var requestHeadersSpec: WebClient.RequestHeadersSpec<*>
  private lateinit var responseSpec: WebClient.ResponseSpec
  private lateinit var documentApiClient: DocumentApiClient

  private val apiTimeout = Duration.ofSeconds(5)
  private val serviceName = "hmpps-managing-prisoner-apps"

  @BeforeEach
  fun setUp() {
    webClient = Mockito.mock(WebClient::class.java)
    requestHeadersUriSpec = Mockito.mock(WebClient.RequestHeadersUriSpec::class.java) as WebClient.RequestHeadersUriSpec<*>
    requestHeadersSpec = Mockito.mock(WebClient.RequestHeadersSpec::class.java) as WebClient.RequestHeadersSpec<*>
    responseSpec = Mockito.mock(WebClient.ResponseSpec::class.java)

    documentApiClient = DocumentApiClient(webClient, apiTimeout, serviceName)
  }

  @Test
  fun `get document file returns response when document api succeeds`() {
    val documentId = "dc705127-b327-4c40-9aec-d7bb5d95891f"
    val body = "test-document".toByteArray()
    val responseEntity = ResponseEntity.status(HttpStatus.OK).body(body)

    Mockito.`when`(webClient.get()).thenReturn(requestHeadersUriSpec)
    Mockito.`when`(requestHeadersUriSpec.uri("/documents/{documentId}/file", documentId)).thenReturn(requestHeadersSpec)
    Mockito.`when`(requestHeadersSpec.header("Service-Name", serviceName)).thenReturn(requestHeadersSpec)
    Mockito.`when`(requestHeadersSpec.retrieve()).thenReturn(responseSpec)
    Mockito.`when`(responseSpec.toEntity(ByteArray::class.java)).thenReturn(Mono.just(responseEntity))

    val result = documentApiClient.getDocumentFile(documentId)

    assertEquals(HttpStatus.OK, result.statusCode)
    assertArrayEquals(body, result.body)
  }

  @Test
  fun `get document file rethrows exception when document api call fails`() {
    val documentId = "dc705127-b327-4c40-9aec-d7bb5d95891f"
    val expectedException = RuntimeException("Document API failure")

    Mockito.`when`(webClient.get()).thenReturn(requestHeadersUriSpec)
    Mockito.`when`(requestHeadersUriSpec.uri("/documents/{documentId}/file", documentId)).thenReturn(requestHeadersSpec)
    Mockito.`when`(requestHeadersSpec.header("Service-Name", serviceName)).thenReturn(requestHeadersSpec)
    Mockito.`when`(requestHeadersSpec.retrieve()).thenReturn(responseSpec)
    Mockito.`when`(responseSpec.toEntity(ByteArray::class.java)).thenReturn(Mono.error(expectedException))

    val thrown = assertThrows(RuntimeException::class.java) {
      documentApiClient.getDocumentFile(documentId)
    }

    assertEquals(expectedException, thrown)
  }
}
