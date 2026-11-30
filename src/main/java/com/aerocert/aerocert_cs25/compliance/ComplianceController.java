package com.aerocert.aerocert_cs25.compliance;

import com.aerocert.aerocert_cs25.manifest.ManifestSessionService;
import com.aerocert.aerocert_cs25.manifest.SubsystemManifest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/compliance")
public class ComplianceController {
  private final ManifestSessionService sessionService;

  public ComplianceController(ManifestSessionService sessionService) {
    this.sessionService = sessionService;
  }

  @PostMapping("/evaluate")
  public SubsystemManifest.SessionEvaluationResponse evaluateDefault() {
    return sessionService.getSession("default");
  }

  @PostMapping("/evaluate/{manifestId}")
  public SubsystemManifest.SessionEvaluationResponse evaluateByManifestId(
          @PathVariable String manifestId
  ) {
    return sessionService.getSession(manifestId);
  }

  @GetMapping("/evaluate/{manifestId}")
  public ComplianceVerdict.EvaluationReport getReportOnly(@PathVariable String manifestId) {
    return sessionService.getSession(manifestId).report();
  }
}
