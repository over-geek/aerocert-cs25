package com.aerocert.aerocert_cs25.compliance;

import com.aerocert.aerocert_cs25.manifest.ManifestGraphMapper;
import com.aerocert.aerocert_cs25.manifest.SubsystemManifest;
import org.apache.jena.rdf.model.Model;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ComplianceEvaluationServiceTest {

  @Test
  void shouldEvaluateModelWithSatisfiedViolatedAndCannotVerifyVerdicts() {
    ManifestGraphMapper mapper = new ManifestGraphMapper();
    SubsystemManifest.ManifestPayload payload = new SubsystemManifest.ManifestPayload(
            "AC-01",
            "EASA-CS25-SUBPART-F",
            List.of(new SubsystemManifest.BayDto("BAY-FWD-L", "Forward Left Bay")),
            List.of(
                    new SubsystemManifest.ComponentDto("BAT-1", "Battery", "BAY-FWD-L", 15, 28, null),
                    new SubsystemManifest.ComponentDto("BAT-2", "Battery", "BAY-FWD-L", null, 28, null),
                    new SubsystemManifest.ComponentDto("EMER-BUS-1", "EmergencyBus", "BAY-FWD-L", null, 28, null)
            ),
            List.of(new SubsystemManifest.PowerFeedDto("BAT-1", "EMER-BUS-1"))
    );

    Model model = mapper.toModel(payload);
    ComplianceEvaluationService service = new ComplianceEvaluationService();
    ComplianceVerdict.EvaluationReport report = service.evaluateModel(model, "EASA-CS25-SUBPART-F");

    assertTrue(report.satisfiedCount() >= 1);
    assertTrue(report.violatedCount() >= 1);
    assertTrue(report.cannotVerifyCount() >= 1);
    assertTrue(report.rules().stream()
            .flatMap(r -> r.findings().stream())
            .anyMatch(f -> f.nodeIri().endsWith("#BAT-1")));
    assertTrue(report.rules().stream()
            .flatMap(r -> r.findings().stream())
            .anyMatch(f -> f.nodeIri().endsWith("#BAT-2")));
  }
}