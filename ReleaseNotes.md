<img align="right" width="200" height="37" src="media/Gematik_Logo_Flag.png"/> <br/>

# Release notes
## Release 2.5.0
- Updated minor/patch versions of dependencies
- updated spring-parent to 4.1.20
- updated docker base image to gematik1/osadl-alpine-openjdk25-jre:1.1.4
- removed unexpected extensions from bundles (if `FEATURE_FLAG_DELETE_UNEXPECTED_EXTENSIONS_ENABLED` is true)
  - resources left orphaned by the removal are removed as well
  - on error, processing is aborted with HTTP 422 (if `FEATURE_FLAG_ERROR_ON_EXTENSION_PROCESSING_ENABLED` is true)

## Release 2.4.1
- arranged jvm options
- fixed handling of falsy custom environment variables (false, 0) in helm chart
- updated spring-parent to 4.1.11
- added header x-sender for header forwarding
- updated docker base image to gematik1/osadl-alpine-openjdk25-jre:1.0.7
- added VEX documents to repository

## Release 2.4.0
- spring boot 4 upgrade
- arranged jvm options and resource limits
- optimized custom environment variables handling in helm chart
- updated docker base image to gematik1/osadl-alpine-openjdk25-jre:1.0.5
- replaced ff FEATURE_FLAG_RELAXED_VALIDATION by x-validation-relaxed request header control

## Release 2.3.0 
- updated base-image and updated from java 21 to java 25
- Removed istio helm chart
- updated spring-parent to version 2.15.6
- activated feign header forwarding

## Release 2.2.1
- updated Plugins and Libraries
- removed FEATURE_FLAG_NEW_API_ENDPOINTS

## Release 2.2.0
- add feature flag FEATURE_FLAG_NEW_API_ENDPOINTS for header propagation of x-fhir-api-version and x-fhir-profile to validation-service
- add support for new hospital location service endpoint
- add support for new fhir storage writer endpoint

## Release 2.1.1
- rename all NCAPI references to fhir-storage-writer

## Release 2.1.0
- renamed feature flag for relaxed validation to `feature.flag.relaxed.validation` and disabled by default
- removed the superseded notification-clearing-api API key 
- update dependencies

## Release 2.0.1
- Updated ospo-resources for adding additional notes and disclaimer
- setting new resources in helm chart
- setting new timeouts and retries in helm chart
- change base chart to istio hostnames
- update dependencies

## Release 2.0.0
- Updated:
  - Spring Parent to 2.7.2
  - Renamed flags for activating relaxed validation and outcome validation log level

## Release 1.6.9
- Removed:
  - JWT Validation

## Release 1.6.7
- Update:
  - Dependency-Updates (CVEs et al.)
  - Extended logging
  - Add context-information (provenance) before pdf will be generated

## Release 1.5.3
- first official GitHub-Release

## Internal Releases - non official GitHub-Releases 
| Version | Acceptance | Productive | Notes | Tickets |
|---------|------------|------------|-------|---------|
| 1.3.5   | x.x.2023   | 28.06.2023 | repeatable bundle id generation. notification id in receipt bundle. spring boot update. logs contain client id | |
| 1.3.4   | 24.04.2023 | not productiv | cve fixes | |
| 1.3.3   | 31.03.2023 | not productiv | k8s release | |
| 1.3.2   | 07.03.2023 | 15.03.2023 | logging switch to json format | |
| 1.3.1   | 09.02.2023 | 22.02.2023 | ik extraction fallback | |
| 1.3.0   | 31.01.2023 | 01.02.2023 | spring boot upgrade | |
| 1.2.0   | 10.01.2023 | 11.01.2022 | threadsafe parsing and extended logging | |
| 1.1.0   | 06.12.2022 | 06.12.2022 | remove address check with hls. fix some critical or blocking Vulnerabilities and Exposures | |
| 1.0.2   | 11.11.2022 | 16.11.2022 | | |
| 1.0.1   | 24.10.2022 | 26.10.2022 | | |
| 1.0.0   | 12.09.2022 | 14.09.2022 | wrong configuration for pdfgen-service client. sets wrong bundle id in receipt bundle. bug with content type in response to user. | DSC2-2946, DSC2-2885, DSC2-2867 |