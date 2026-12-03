package de.gematik.demis.reportprocessingservice.testobjects;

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

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.parser.IParser;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Resource;

public class TestUtils {

  public static IParser getJsonParser() {
    return FhirContext.forR4Cached().newJsonParser();
  }

  public static String toJson(final IBaseResource resource) {
    return getJsonParser().encodeResourceToString(resource);
  }

  public static <T extends Resource> T entryResource(
      final Bundle bundle, final int index, final Class<T> type) {
    return type.cast(bundle.getEntry().get(index).getResource());
  }

  public static int indexOfFirst(final Bundle bundle, final Class<? extends Resource> type) {
    for (int i = 0; i < bundle.getEntry().size(); i++) {
      if (type.isInstance(bundle.getEntry().get(i).getResource())) {
        return i;
      }
    }
    throw new AssertionError("No " + type.getSimpleName() + " in bundle");
  }
}
