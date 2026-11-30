package com.aerocert.aerocert_cs25.manifest;

import com.aerocert.aerocert_cs25.compliance.ComplianceEvaluationService;
import com.aerocert.aerocert_cs25.compliance.ComplianceVerdict;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ManifestSessionService {
  private final ManifestGraphMapper mapper;
  private final ComplianceEvaluationService evaluationService;
  private final Map<String, StoredSession> sessions = new ConcurrentHashMap<>();

  public ManifestSessionService(
          ManifestGraphMapper mapper,
          ComplianceEvaluationService evaluationService
  ) {
    this.mapper = mapper;
    this.evaluationService = evaluationService;
    SubsystemManifest.ManifestPayload seed = defaultSeedManifest();
    sessions.put("default", new StoredSession("default", seed.aircraftId(), seed.profile(), mapper.toModel(seed)));
  }

  public SubsystemManifest.SessionEvaluationResponse uploadManifest(SubsystemManifest.ManifestPayload payload) {
    String id = "man-" + UUID.randomUUID().toString().substring(0, 8);
    String aircraftId = (payload.aircraftId() == null || payload.aircraftId().isBlank()) ? "AC-01" : payload.aircraftId();
    String profile = (payload.profile() == null || payload.profile().isBlank()) ? "EASA-CS25-SUBPART-F" : payload.profile();

    Model model = mapper.toModel(payload);
    StoredSession session = new StoredSession(id, aircraftId, profile, model);
    sessions.put(id, session);
    return snapshot(session);
  }

  public SubsystemManifest.SessionEvaluationResponse getSession(String manifestId) {
    StoredSession session = requireSession(manifestId);
    return snapshot(session);
  }

  public SubsystemManifest.SessionEvaluationResponse patchComponent(
          String manifestId,
          String componentId,
          SubsystemManifest.ComponentPatchRequest patch
  ) {
    StoredSession session = requireSession(manifestId);
    Model model = session.model();
    Resource compRes = model.createResource(ManifestGraphMapper.INST_NS + componentId);

    Property locatedInBay = model.createProperty(ManifestGraphMapper.AC_NS + "locatedInBay");
    Property enduranceMinutes = model.createProperty(ManifestGraphMapper.AC_NS + "enduranceMinutes");
    Property ratedVoltage = model.createProperty(ManifestGraphMapper.AC_NS + "ratedVoltage");

    if (patch.bayId() != null && !patch.bayId().isBlank()) {
      model.removeAll(compRes, locatedInBay, null);
      model.add(compRes, locatedInBay, model.createResource(ManifestGraphMapper.INST_NS + patch.bayId()));
    }

    if (patch.clearEnduranceMinutes()) {
      model.removeAll(compRes, enduranceMinutes, null);
    } else if (patch.enduranceMinutes() != null) {
      model.removeAll(compRes, enduranceMinutes, null);
      model.add(compRes, enduranceMinutes,
              model.createTypedLiteral(String.valueOf(patch.enduranceMinutes()), XSDDatatype.XSDinteger));
    }

    if (patch.ratedVoltage() != null) {
      model.removeAll(compRes, ratedVoltage, null);
      model.add(compRes, ratedVoltage,
              model.createTypedLiteral(String.valueOf(patch.ratedVoltage()), XSDDatatype.XSDinteger));
    }

    return snapshot(session);
  }

  public SubsystemManifest.SessionEvaluationResponse mutateFeed(
          String manifestId,
          SubsystemManifest.FeedMutationRequest mutation
  ) {
    StoredSession session = requireSession(manifestId);
    Model model = session.model();
    Property feedsPowerTo = model.createProperty(ManifestGraphMapper.AC_NS + "feedsPowerTo");

    Resource fromRes = model.createResource(ManifestGraphMapper.INST_NS + mutation.fromComponentId());
    Resource toRes = model.createResource(ManifestGraphMapper.INST_NS + mutation.toComponentId());

    if ("REMOVE".equalsIgnoreCase(mutation.action())) {
      model.remove(fromRes, feedsPowerTo, toRes);
    } else {
      model.add(fromRes, feedsPowerTo, toRes);
    }

    return snapshot(session);
  }

  private StoredSession requireSession(String manifestId) {
    StoredSession session = sessions.get(manifestId);
    if (session == null) {
      throw new IllegalArgumentException("Unknown manifest session: " + manifestId);
    }
    return session;
  }

  private SubsystemManifest.SessionEvaluationResponse snapshot(StoredSession session) {
    SubsystemManifest.ManifestPayload payload =
            mapper.toPayload(session.model(), session.aircraftId(), session.profile());
    ComplianceVerdict.EvaluationReport report =
            evaluationService.evaluateModel(session.model(), session.profile());
    return new SubsystemManifest.SessionEvaluationResponse(session.manifestId(), payload, report);
  }

  private SubsystemManifest.ManifestPayload defaultSeedManifest() {
    return new SubsystemManifest.ManifestPayload(
            "AC-01",
            "EASA-CS25-SUBPART-F",
            List.of(new SubsystemManifest.BayDto("BAY-FWD-L", "Forward Left Avionics/Power Bay")),
            List.of(
                    new SubsystemManifest.ComponentDto("BAT-1", "Battery", "BAY-FWD-L", 15, 28, null),
                    new SubsystemManifest.ComponentDto("BAT-2", "Battery", "BAY-FWD-L", null, 28, null),
                    new SubsystemManifest.ComponentDto("EMER-BUS-1", "EmergencyBus", "BAY-FWD-L", null, 28, null)
            ),
            List.of(new SubsystemManifest.PowerFeedDto("BAT-1", "EMER-BUS-1"))
    );
  }

  private record StoredSession(
          String manifestId,
          String aircraftId,
          String profile,
          Model model
  ) {}
}
