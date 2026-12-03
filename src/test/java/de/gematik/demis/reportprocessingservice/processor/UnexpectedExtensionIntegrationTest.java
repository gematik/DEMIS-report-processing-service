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

import static de.gematik.demis.reportprocessingservice.testobjects.TestUtils.entryResource;
import static de.gematik.demis.reportprocessingservice.testobjects.TestUtils.getJsonParser;
import static de.gematik.demis.reportprocessingservice.testobjects.TestUtils.indexOfFirst;
import static de.gematik.demis.reportprocessingservice.testobjects.TestUtils.toJson;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

import de.gematik.demis.reportprocessingservice.connectors.fhirstorage.FhirStorageWriterClient;
import de.gematik.demis.reportprocessingservice.connectors.hls.HospitalLocationServiceClient;
import de.gematik.demis.reportprocessingservice.connectors.pdf.PdfGenerationConnectionService;
import de.gematik.demis.reportprocessingservice.connectors.validation.ValidationServiceClient;
import de.gematik.demis.reportprocessingservice.testobjects.TestObjects;
import de.gematik.demis.service.base.error.ServiceException;
import feign.Request;
import feign.Response;
import java.util.List;
import java.util.Optional;
import org.hl7.fhir.instance.model.api.IBaseHasExtensions;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Extension;
import org.hl7.fhir.r4.model.OperationOutcome;
import org.hl7.fhir.r4.model.OperationOutcome.IssueSeverity;
import org.hl7.fhir.r4.model.OperationOutcome.IssueType;
import org.hl7.fhir.r4.model.OperationOutcome.OperationOutcomeIssueComponent;
import org.hl7.fhir.r4.model.Organization;
import org.hl7.fhir.r4.model.Parameters;
import org.hl7.fhir.r4.model.QuestionnaireResponse;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.StringType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Unexpected extensions reported by the validation service are removed before the bundle is sent to
 * the FSW. The extensions are added to the standard bed occupancy example within the test cases.
 */
@SpringBootTest
@EnableAutoConfiguration(exclude = {SpringDocConfiguration.class})
@TestPropertySource(
    properties = {
      "FEATURE_FLAG_DELETE_UNEXPECTED_EXTENSIONS_ENABLED=true",
      "FEATURE_FLAG_ERROR_ON_EXTENSION_PROCESSING_ENABLED=true"
    })
class UnexpectedExtensionIntegrationTest {

  private static final String REMOVED_ORGANIZATION_URL =
      "https://example.org/unexpected-organization";
  private static final String KEPT_ORGANIZATION_URL = "https://example.org/allowed-organization";
  private static final String REMOVED_QUESTIONNAIRE_RESPONSE_URL =
      "https://example.org/unexpected-questionnaire-response";
  private static final String REMOVED_PRIMITIVE_URL = "https://example.org/unexpected-name";
  private static final String KEPT_PRIMITIVE_URL = "https://example.org/allowed-name";
  private static final String REMOVED_CHOICE_URL = "https://example.org/unexpected-value";
  private static final String KEPT_CHOICE_URL = "https://example.org/allowed-value";
  private static final String UNRESOLVABLE_LOCATION = "Bundle.entry[9999].resource.extension[0]";

  private static final String REQUEST_ID = "request-id";
  private static final String IK_NUMBER = "987654321";
  private static final String AZP = "demis-test";
  private static final String TOKEN = "******";

  private static final String VALIDATION_MESSAGE_ID_SYSTEM =
      "http://hl7.org/fhir/java-core-messageId";
  private static final String UNEXPECTED_EXTENSION_MESSAGE_ID = "Unexpected_Extension";

  @MockitoBean ValidationServiceClient validationServiceClient;
  @MockitoBean FhirStorageWriterClient fhirStorageWriterClient;
  @MockitoBean PdfGenerationConnectionService pdfGenerationConnectionService;
  @MockitoBean HospitalLocationServiceClient hospitalLocationServiceClient;

  @Autowired private ReportProcessingService underTest;

  private static Response createResponse(final int status, final String content) {
    return Response.builder()
        .status(status)
        .body(content, UTF_8)
        .request(mock(Request.class))
        .build();
  }

  private static void addExtensions(final IBaseHasExtensions element, final String... urls) {
    for (final String url : urls) {
      final var extension = element.addExtension();
      extension.setUrl(url);
      extension.setValue(new StringType("value"));
    }
  }

  private static void assertRemovedExtensionsSummary(
      final OperationOutcome outcome, final int removedCount) {
    assertThat(outcome.getIssue())
        .extracting(
            OperationOutcomeIssueComponent::getSeverity,
            OperationOutcomeIssueComponent::getCode,
            OperationOutcomeIssueComponent::getDiagnostics)
        .containsOnlyOnce(
            tuple(
                IssueSeverity.WARNING,
                IssueType.INFORMATIONAL,
                "%d unerwartete Extension(s) wurden entfernt".formatted(removedCount)));
  }

  private static void assertRemovedResourceWarning(
      final OperationOutcome outcome, final String fullUrl, final int entryIndex) {
    assertThat(outcome.getIssue())
        .extracting(
            OperationOutcomeIssueComponent::getSeverity,
            OperationOutcomeIssueComponent::getCode,
            OperationOutcomeIssueComponent::getDiagnostics,
            issue -> issue.getLocation().stream().map(StringType::getValue).toList())
        .containsOnlyOnce(
            tuple(
                IssueSeverity.WARNING,
                IssueType.INFORMATIONAL,
                "Resource '%s' wurde aus dem Bundle entfernt, da sie nicht mehr referenziert wird."
                    .formatted(fullUrl),
                List.of("Bundle.entry[%d]".formatted(entryIndex))));
  }

  private static int addOrganization(final Bundle bundle, final String fullUrl, final String id) {
    final Organization organization = new Organization();
    organization.setId(id);
    organization.setName(id);
    final int index = bundle.getEntry().size();
    bundle.addEntry().setFullUrl(fullUrl).setResource(organization);
    return index;
  }

  private static Bundle loadDefaultBundle() {
    return getJsonParser().parseResource(Bundle.class, TestObjects.standardContent());
  }

  @BeforeEach
  void init() {
    when(fhirStorageWriterClient.sendNotificationToFhirStorageWriter(anyString()))
        .thenReturn(ResponseEntity.ok().build());
    when(pdfGenerationConnectionService.generateBedOccupancyReceipt(any(Bundle.class), any()))
        .thenReturn(Optional.empty());
    when(hospitalLocationServiceClient.getHospitalData(anyString()))
        .thenReturn(
            ResponseEntity.ok().body(singletonList(TestObjects.standardHospitalLocation())));
  }

  /**
   * Adds unexpected and allowed extensions to the example bundle and mocks the validation service
   * to report the unexpected ones.
   */
  private Bundle createBundleWithUnexpectedExtensionsAndMockValidationOutput() {
    final Bundle bundle = loadDefaultBundle();
    final int organizationIndex = indexOfFirst(bundle, Organization.class);
    final int responseIndex = indexOfFirst(bundle, QuestionnaireResponse.class);

    final Organization organization = entryResource(bundle, organizationIndex, Organization.class);
    addExtensions(organization, REMOVED_ORGANIZATION_URL, KEPT_ORGANIZATION_URL);
    addExtensions(organization.getNameElement(), REMOVED_PRIMITIVE_URL, KEPT_PRIMITIVE_URL);

    final QuestionnaireResponse response =
        entryResource(bundle, responseIndex, QuestionnaireResponse.class);
    addExtensions(response, REMOVED_QUESTIONNAIRE_RESPONSE_URL);

    final var answer = response.getItem().get(0).getAnswer().get(0);
    addExtensions(answer.getValue(), REMOVED_CHOICE_URL, KEPT_CHOICE_URL);

    mockValidationWithUnexpectedExtensions(
        "Bundle.entry[%d].resource.extension[0]".formatted(organizationIndex),
        // location path can contain the resource type/id as comment
        "Bundle.entry[%d].resource/*QuestionnaireResponse/%s*/.extension[0]"
            .formatted(responseIndex, response.getIdElement().getIdPart()),
        "Bundle.entry[%d].resource.name.extension[0]".formatted(organizationIndex),
        // choice types are reported in a non FHIRPath conformant way
        "Bundle.entry[%d].resource.item[0].answer[0].value[x].extension[0]"
            .formatted(responseIndex));

    return bundle;
  }

  @Test
  void shouldRemoveReportedUnexpectedExtensionsBeforeSendingToFsw() {
    final SentReport result =
        executeTest(createBundleWithUnexpectedExtensionsAndMockValidationOutput());

    assertThat(toJson(result.bundle()))
        .doesNotContain(
            REMOVED_ORGANIZATION_URL,
            REMOVED_QUESTIONNAIRE_RESPONSE_URL,
            REMOVED_PRIMITIVE_URL,
            REMOVED_CHOICE_URL)
        .contains(KEPT_ORGANIZATION_URL, KEPT_PRIMITIVE_URL, KEPT_CHOICE_URL);

    // one warning for each unexpected extension (validation outcome) and one for the removed
    // summary
    assertThat(result.outcome().getIssue())
        .filteredOn(issue -> issue.getSeverity() == IssueSeverity.WARNING)
        .hasSize(4 + 1);
    assertRemovedExtensionsSummary(result.outcome(), 4);
  }

  @Test
  void shouldRemoveResourcesOnlyReferencedByRemovedExtensionAndReportWarning() {
    final String orphanUrl = "urn:uuid:11111111-1111-4111-8111-111111111111";
    final String keptUrl = "urn:uuid:22222222-2222-4222-8222-222222222222";
    final Bundle bundle = loadDefaultBundle();
    final int organizationIndex = indexOfFirst(bundle, Organization.class);

    final int orphanIndex = addOrganization(bundle, orphanUrl, "orphan-organization");
    addOrganization(bundle, keptUrl, "kept-organization");

    final Organization organization = entryResource(bundle, organizationIndex, Organization.class);
    organization.addExtension(new Extension(REMOVED_ORGANIZATION_URL, new Reference(orphanUrl)));
    organization.addExtension(new Extension(KEPT_ORGANIZATION_URL, new Reference(keptUrl)));

    mockValidationWithUnexpectedExtensions(
        "Bundle.entry[%d].resource.extension[0]".formatted(organizationIndex));

    final SentReport result = executeTest(bundle);

    assertThat(toJson(result.bundle()))
        .doesNotContain(REMOVED_ORGANIZATION_URL, orphanUrl)
        .contains(KEPT_ORGANIZATION_URL, keptUrl);
    assertThat(result.bundle().getEntry()).hasSize(bundle.getEntry().size() - 1);

    // one warning for the removed extension (validation), one for the removed resource and one
    // summary warning about the removed extensions
    assertThat(result.outcome().getIssue())
        .filteredOn(issue -> issue.getSeverity() == IssueSeverity.WARNING)
        .hasSize(3);
    assertRemovedExtensionsSummary(result.outcome(), 1);
    assertRemovedResourceWarning(result.outcome(), orphanUrl, orphanIndex);
  }

  @Test
  void shouldThrowUnprocessableContentForUnresolvableLocation() {
    mockValidationWithUnexpectedExtensions(UNRESOLVABLE_LOCATION);
    final Bundle bundle = loadDefaultBundle();

    final ServiceException exception =
        catchThrowableOfType(ServiceException.class, () -> callService(bundle));

    assertThat(exception).isNotNull();
    assertThat(exception.getResponseStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(exception.getErrorCode()).isEqualTo("EXTENSION_CLEANUP_FAILED");
    verifyNoInteractions(fhirStorageWriterClient);
  }

  private void mockValidationWithUnexpectedExtensions(final String... locations) {
    final OperationOutcome outcome = new OperationOutcome();
    for (final String location : locations) {
      outcome
          .addIssue()
          .setSeverity(IssueSeverity.WARNING)
          .setCode(IssueType.PROCESSING)
          .setDetails(
              new CodeableConcept()
                  .addCoding(
                      new Coding()
                          .setSystem(VALIDATION_MESSAGE_ID_SYSTEM)
                          .setCode(UNEXPECTED_EXTENSION_MESSAGE_ID)))
          .setDiagnostics("Es wurde eine unerwartete Extension gefunden")
          .addLocation(location);
    }
    when(validationServiceClient.validateBundleJson(anyString()))
        .thenReturn(createResponse(200, toJson(outcome)));
  }

  /** Processes the bundle and returns the response outcome and the bundle sent to the FSW. */
  private SentReport executeTest(final Bundle bundle) {
    final String responseBody = callService(bundle).getBody();

    final Parameters parameters = getJsonParser().parseResource(Parameters.class, responseBody);
    final OperationOutcome outcome =
        (OperationOutcome) parameters.getParameter("operationOutcome").getResource();

    final ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
    verify(fhirStorageWriterClient).sendNotificationToFhirStorageWriter(captor.capture());
    final Bundle transaction = getJsonParser().parseResource(Bundle.class, captor.getValue());
    return new SentReport(outcome, (Bundle) transaction.getEntryFirstRep().getResource());
  }

  private ResponseEntity<String> callService(final Bundle bundle) {
    return underTest.process(
        toJson(bundle), APPLICATION_JSON, REQUEST_ID, APPLICATION_JSON, IK_NUMBER, AZP, TOKEN);
  }

  private record SentReport(OperationOutcome outcome, Bundle bundle) {}

  @Nested
  @TestPropertySource(properties = "FEATURE_FLAG_DELETE_UNEXPECTED_EXTENSIONS_ENABLED=false")
  class DeleteUnexpectedExtensionsDisabled {

    @Test
    void shouldNotRemoveAnyExtension() {
      final Bundle bundle = createBundleWithUnexpectedExtensionsAndMockValidationOutput();

      final SentReport result = executeTest(bundle);

      assertThat(toJson(result.bundle()))
          .contains(
              REMOVED_ORGANIZATION_URL,
              KEPT_ORGANIZATION_URL,
              REMOVED_QUESTIONNAIRE_RESPONSE_URL,
              REMOVED_PRIMITIVE_URL,
              KEPT_PRIMITIVE_URL,
              REMOVED_CHOICE_URL,
              KEPT_CHOICE_URL);
      assertThat(result.bundle().getEntry()).hasSize(bundle.getEntry().size());
      assertThat(result.outcome().getIssue())
          .extracting(OperationOutcomeIssueComponent::getDiagnostics)
          .noneMatch(diagnostics -> diagnostics != null && diagnostics.contains("wurden entfernt"));
    }
  }

  @Nested
  @TestPropertySource(properties = "FEATURE_FLAG_ERROR_ON_EXTENSION_PROCESSING_ENABLED=false")
  class CleanupFailOnErrorDisabled {

    @Test
    void shouldIgnoreUnresolvableLocationAndContinueProcessing() {
      final Bundle bundle = loadDefaultBundle();
      mockValidationWithUnexpectedExtensions(UNRESOLVABLE_LOCATION);

      final SentReport result = executeTest(bundle);

      assertThat(result.bundle().getEntry()).hasSize(bundle.getEntry().size());
    }
  }
}
