package de.gematik.demis.reportprocessingservice.processor;

/*-
 * #%L
 * report-processing-service
 * %%
 * Copyright (C) 2025 - 2026 gematik GmbH
 * %%
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the
 * European Commission – subsequent versions of the EUPL (the "Licence").
 * You may not use this work except in compliance with the Licence.
 *
 * You find a copy of the Licence in the "Licence" file or at
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either expressed or implied.
 * In case of changes by gematik find details in the "Readme" file.
 *
 * See the Licence for the specific language governing permissions and limitations under the Licence.
 *
 * *******
 *
 * For additional notes and disclaimer from gematik and in case of changes by gematik,
 * find details in the "Readme" file.
 * #L%
 */

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_XML;

import ca.uhn.fhir.context.FhirContext;
import de.gematik.demis.fhirparserlibrary.FhirParser;
import de.gematik.demis.fhirparserlibrary.ParsingException;
import de.gematik.demis.reportprocessingservice.connectors.ces.ContextEnrichmentService;
import de.gematik.demis.reportprocessingservice.connectors.fhirstorage.FhirStorageWriterConnectionService;
import de.gematik.demis.reportprocessingservice.connectors.pdf.PdfGenerationConnectionService;
import de.gematik.demis.reportprocessingservice.connectors.validation.ValidationResult;
import de.gematik.demis.reportprocessingservice.connectors.validation.ValidationServiceConnectionService;
import de.gematik.demis.reportprocessingservice.internal.HospitalLocationDataValidatorService;
import de.gematik.demis.reportprocessingservice.internal.ReportEnrichmentService;
import de.gematik.demis.reportprocessingservice.objects.TestObjects;
import de.gematik.demis.service.base.fhir.cleanup.ExtensionCleanupService;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.OperationOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class ReportProcessingServiceTest {

  private static final FhirContext FHIR_CONTEXT = FhirContext.forR4Cached();

  private static final String IK_NUMBER = "987654321";
  private static final String AZP = "demis-test";
  private static final String TOKEN = "Bearer test";
  private Bundle bundle;
  private String content;

  @Mock private ValidationServiceConnectionService validationServiceConnectionServiceMock;
  @Mock private FhirStorageWriterConnectionService fhirStorageWriterConnectionServiceMock;
  @Mock private HospitalLocationDataValidatorService hospitalLocationDataValidatorServiceMock;
  @Mock private ReportEnrichmentService reportEnrichmentServiceMock;
  @Mock private FhirParser fhirParserService;
  @Mock private PdfGenerationConnectionService pdfGenerationConnectionService;
  @Mock private ContextEnrichmentService contextEnrichmentService;
  @Mock private ExtensionCleanupService extensionCleanupService;

  @InjectMocks private ReportProcessingService underTest;

  @BeforeEach
  void setUp() {
    underTest.setFeatureFlagDeleteUnexpectedExtensionsEnabled(true);
    underTest.init();
    bundle = TestObjects.bundles().minimalBundle();
    content = FHIR_CONTEXT.newJsonParser().encodeResourceToString(bundle);
    lenient()
        .when(fhirParserService.parseBundleOrParameter(content, APPLICATION_JSON.getSubtype()))
        .thenReturn(bundle);
    lenient()
        .when(fhirParserService.encode(any(), eq(APPLICATION_XML.getSubtype())))
        .thenReturn("foobar2");
    when(validationServiceConnectionServiceMock.validateBundle(any(), any()))
        .thenReturn(new ValidationResult(true, new OperationOutcome()));
  }

  private ResponseEntity<String> callService() {
    return underTest.process(
        content, APPLICATION_JSON, "request-id", APPLICATION_XML, IK_NUMBER, AZP, TOKEN);
  }

  @Test
  void shouldCallParsingServiceForParseAndEncode() throws ParsingException {
    String process = callService().getBody();

    assertThat(process).isEqualTo("foobar2");
  }

  @Test
  void shouldCallValidationServiceConnectionService() {
    String process = callService().getBody();

    assertThat(process).isEqualTo("foobar2");

    verify(validationServiceConnectionServiceMock).validateBundle(APPLICATION_JSON, content);
  }

  @Test
  void shouldReturnResponseEntityWithNotOk() {
    OperationOutcome operationOutcome = new OperationOutcome();
    operationOutcome.setId("someId");
    when(validationServiceConnectionServiceMock.validateBundle(any(), any()))
        .thenReturn(new ValidationResult(false, operationOutcome));

    ResponseEntity<String> process = callService();

    assertThat(process.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(process.getBody()).isEqualTo("foobar2");
  }

  @Test
  void shouldCallEnrichmentService() throws ParsingException {
    callService();

    verify(reportEnrichmentServiceMock).enrichReportBundle(bundle, "request-id");
  }

  @Test
  void shouldCallContextEnrichmentService() throws ParsingException {
    callService();

    verify(contextEnrichmentService).enrichBundleWithContextInformation(bundle, TOKEN);
  }

  @Test
  void shouldNotDeleteUnexpectedExtensionsIfFFisFalse() {
    underTest.setFeatureFlagDeleteUnexpectedExtensionsEnabled(false);
    callService();

    verifyNoInteractions(extensionCleanupService);
  }

  @Test
  void shouldCallExtensionCleanupServiceBeforeEnrichmentsAndStore() {
    final OperationOutcome validationOutcome = new OperationOutcome();
    when(validationServiceConnectionServiceMock.validateBundle(any(), any()))
        .thenReturn(new ValidationResult(true, validationOutcome));

    callService();

    final InOrder inOrder =
        inOrder(
            extensionCleanupService,
            reportEnrichmentServiceMock,
            contextEnrichmentService,
            fhirStorageWriterConnectionServiceMock);
    inOrder.verify(extensionCleanupService).cleanupUnexpectedExtensions(bundle, validationOutcome);
    inOrder.verify(reportEnrichmentServiceMock).enrichReportBundle(bundle, "request-id");
    inOrder.verify(contextEnrichmentService).enrichBundleWithContextInformation(bundle, TOKEN);
    inOrder.verify(fhirStorageWriterConnectionServiceMock).sendReportBundleToFhirStorage(bundle);
  }
}
