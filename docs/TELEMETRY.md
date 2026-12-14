# Launcher telemetry and diagnostic reports

CastBay Launcher sends anonymous compatibility telemetry and diagnostic reports to the private CastBay service at `https://cast.weenas.com`.

## Telemetry endpoint

`POST https://cast.weenas.com/api/launcher/telemetry` accepts a JSON object with these fields:

| Field | Meaning |
| --- | --- |
| `installation_id` | Random installation identifier (UUID); not derived from hardware. |
| `reason` | `first_run`, `version_change`, or `daily`. |
| `app_version` | Launcher version name. |
| `version_code` | Positive integer build version. |
| `android_version` | Android release string. |
| `api_level` | Positive integer Android API level. |
| `manufacturer` | Android manufacturer. |
| `model` | Android model. |
| `screen_class` | `4k_class`, `1080p_class`, `720p_class`, or `other`. |
| `language` | Device language tag. |
| `region` | Two-letter region code, or an empty string when unavailable. |
| `local_day` | Local calendar day in `YYYY-MM-DD` format. |

The service records installation attributes, event types, and active days for compatibility and version trends. It does not receive an account identifier or hardware-derived installation ID.

## Diagnostic endpoint

`POST https://cast.weenas.com/api/launcher/logs` accepts a `text/plain` body and an `X-Report-ID` header in `TV-<UUID>` format. Automated crash reports are limited to 48 KiB. A larger diagnostic report can be submitted only after the user confirms the upload in the app's About screen; that upload is limited to 2 MiB. Reports are held in private support storage for failure investigation. Rate limiting stores a one-way hash of the request IP combined with the UTC day, not the raw IP in the report database.

## Consent and legacy URLs

Collection is off by default. The first launch presents a consent notice before collection can be enabled, and the setting can be changed later. Declining or disabling collection stops telemetry; disabling also clears the local installation identifier and pending report data.

Older app builds use the launcher's `/api/v1/telemetry` and `/api/v1/logs` URLs. Those routes temporarily forward POST requests to the new service so existing installs can continue to report. They accept no other methods and contain no database or report-storage logic. The compatibility routes can be removed after a compatible app release has been broadly adopted and legacy traffic has drained.
