package com.aerocert.aerocert_cs25.compliance;

import java.util.List;

public class ComplianceVerdict {
  public enum Status {
    SATISFIED,
    VIOLATED,
    CANNOT_VERIFY
  }

  public record Finding(
          String nodeIri,
          String nodeLabel,
          String propertyIri,
          String componentType,
          String message
  ) {}

  public record RuleEvaluation(
          String ruleCode,
          String clauseRef,
          String ruleTitle,
          Status status,
          List<Finding> findings
  ) {}

  public record EvaluationReport(
          String profile,
          int totalRules,
          long satisfiedCount,
          long violatedCount,
          long cannotVerifyCount,
          List<String> inferredClaims,
          List<RuleEvaluation> rules
  ) {}
}
