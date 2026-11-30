package com.aerocert.aerocert_cs25.manifest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/manifests")
public class ManifestController {
  private final ManifestSessionService sessionService;

  public ManifestController(ManifestSessionService sessionService) {
    this.sessionService = sessionService;
  }

  @PostMapping
  public ResponseEntity<SubsystemManifest.SessionEvaluationResponse> uploadManifest(
          @RequestBody SubsystemManifest.ManifestPayload payload
  ) {
    return ResponseEntity.status(HttpStatus.CREATED).body(sessionService.uploadManifest(payload));
  }

  @GetMapping("/{manifestId}")
  public SubsystemManifest.SessionEvaluationResponse getSession(@PathVariable String manifestId) {
    return sessionService.getSession(manifestId);
  }

  @PostMapping("/{manifestId}/feeds")
  public SubsystemManifest.SessionEvaluationResponse mutateFeed(
          @PathVariable String manifestId,
          @RequestBody SubsystemManifest.FeedMutationRequest mutation
  ) {
    return sessionService.mutateFeed(manifestId, mutation);
  }

  @PatchMapping("/{manifestId}/components/{componentId}")
  public SubsystemManifest.SessionEvaluationResponse patchComponent(
          @PathVariable String manifestId,
          @PathVariable String componentId,
          @RequestBody SubsystemManifest.ComponentPatchRequest patch
  ) {
    return sessionService.patchComponent(manifestId, componentId, patch);
  }

}
