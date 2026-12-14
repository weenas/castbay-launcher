import { forwardLegacyReport } from "../../_legacy_telemetry_forwarder.mjs";

export async function onRequest(context) {
  return forwardLegacyReport(context, "telemetry");
}
