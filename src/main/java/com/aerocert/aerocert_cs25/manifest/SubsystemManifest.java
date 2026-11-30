package com.aerocert.aerocert_cs25.manifest;

import com.aerocert.aerocert_cs25.compliance.ComplianceVerdict;

import java.util.List;

public class SubsystemManifest {
  public record ComponentDto(
          String id,
          String type,
          String bayId,
          Integer enduranceMinutes,
          Integer ratedVoltage,
          String dalLevel
  ) {}

  public record PowerFeedDto(
          String fromComponentId,
          String toComponentId
  ) {}

  public record BayDto(
          String id,
          String label
  ) {}

  public record ManifestPayload(
          String aircraftId,
          String profile,
          List<BayDto> bays,
          List<ComponentDto> components,
          List<PowerFeedDto> powerFeeds
  ) {}

  public record ComponentPatchRequest(
          String bayId,
          Integer enduranceMinutes,
          Integer ratedVoltage,
          String dalLevel,
          boolean clearEnduranceMinutes
  ) {}

  public record FeedMutationRequest(
          String action,
          String fromComponentId,
          String toComponentId
  ) {}

  public record SessionEvaluationResponse(
          String manifestId,
          ManifestPayload manifest,
          ComplianceVerdict.EvaluationReport report
  ) {}
}
