package com.aerocert.aerocert_cs25.manifest;

import com.aerocert.aerocert_cs25.config.AeroCertConstants;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.*;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ManifestGraphMapper {
  public static final String AC_NS = AeroCertConstants.AC_NS;
  public static final String INST_NS = AeroCertConstants.INST_NS;

  private static final Set<String> KNOWN_COMPONENT_TYPES = Set.of(
          "Battery",
          "Generator",
          "PowerSource",
          "ElectricalBus",
          "EssentialBus",
          "EmergencyBus",
          "FlightControlComputer",
          "SubsystemElement"
  );

  public Model toModel(SubsystemManifest.ManifestPayload payload) {
    Model model = ModelFactory.createDefaultModel();
    model.setNsPrefix("ac", AC_NS);
    model.setNsPrefix("inst", INST_NS);

    Property feedsPowerTo = model.createProperty(AC_NS + "feedsPowerTo");
    Property locatedInBay = model.createProperty(AC_NS + "locatedInBay");
    Property enduranceMinutes = model.createProperty(AC_NS + "enduranceMinutes");
    Property ratedVoltage = model.createProperty(AC_NS + "ratedVoltage");

    Resource bayClass = model.createResource(AC_NS + "InstallationBay");

    if (payload.bays() != null) {
      for (SubsystemManifest.BayDto bay : payload.bays()) {
        Resource bayRes = model.createResource(INST_NS + bay.id());
        model.add(bayRes, RDF.type, bayClass);
        if (bay.label() != null && !bay.label().isBlank()) {
          model.add(bayRes, RDFS.label, bay.label());
        }
      }
    }

    if (payload.components() != null) {
      for (SubsystemManifest.ComponentDto comp : payload.components()) {
        Resource compRes = model.createResource(INST_NS + comp.id());
        String typeName = (comp.type() != null && !comp.type().isBlank())
                ? comp.type()
                : "SubsystemElement";
        Resource typeRes = model.createResource(AC_NS + typeName);
        model.add(compRes, RDF.type, typeRes);

        if (comp.bayId() != null && !comp.bayId().isBlank()) {
          Resource bayRes = model.createResource(INST_NS + comp.bayId());
          model.add(compRes, locatedInBay, bayRes);
        }
        if (comp.enduranceMinutes() != null) {
          model.add(compRes, enduranceMinutes,
                  model.createTypedLiteral(String.valueOf(comp.enduranceMinutes()), XSDDatatype.XSDinteger));
        }
        if (comp.ratedVoltage() != null) {
          model.add(compRes, ratedVoltage,
                  model.createTypedLiteral(String.valueOf(comp.ratedVoltage()), XSDDatatype.XSDinteger));
        }
      }
    }

    if (payload.powerFeeds() != null) {
      for (SubsystemManifest.PowerFeedDto feed : payload.powerFeeds()) {
        Resource fromRes = model.createResource(INST_NS + feed.fromComponentId());
        Resource toRes = model.createResource(INST_NS + feed.toComponentId());
        model.add(fromRes, feedsPowerTo, toRes);
      }
    }

    return model;
  }

  public SubsystemManifest.ManifestPayload toPayload(
          Model model,
          String aircraftId,
          String profile
  ) {
    Property feedsPowerTo = model.createProperty(AC_NS + "feedsPowerTo");
    Property locatedInBay = model.createProperty(AC_NS + "locatedInBay");
    Property enduranceMinutes = model.createProperty(AC_NS + "enduranceMinutes");
    Property ratedVoltage = model.createProperty(AC_NS + "ratedVoltage");
    Resource bayClass = model.createResource(AC_NS + "InstallationBay");

    List<SubsystemManifest.BayDto> bays = new ArrayList<>();
    StmtIterator bayIt = model.listStatements(null, RDF.type, bayClass);
    while (bayIt.hasNext()) {
      Resource bayRes = bayIt.nextStatement().getSubject();
      String label = bayRes.hasProperty(RDFS.label) ? bayRes.getProperty(RDFS.label).getString() : bayRes.getLocalName();
      bays.add(new SubsystemManifest.BayDto(bayRes.getLocalName(), label));
    }

    Map<String, SubsystemManifest.ComponentDto> componentsById = new LinkedHashMap<>();
    StmtIterator typeIt = model.listStatements(null, RDF.type, (org.apache.jena.rdf.model.RDFNode) null);
    while (typeIt.hasNext()) {
      Statement stmt = typeIt.nextStatement();
      Resource subj = stmt.getSubject();
      if (!stmt.getObject().isURIResource()) continue;
      String typeLocal = stmt.getObject().asResource().getLocalName();
      if (!KNOWN_COMPONENT_TYPES.contains(typeLocal)) continue;

      String id = subj.getLocalName();
      String bayId = subj.hasProperty(locatedInBay)
              ? subj.getProperty(locatedInBay).getObject().asResource().getLocalName()
              : null;
      Integer endurance = subj.hasProperty(enduranceMinutes)
              ? subj.getProperty(enduranceMinutes).getInt()
              : null;
      Integer voltage = subj.hasProperty(ratedVoltage)
              ? subj.getProperty(ratedVoltage).getInt()
              : null;

      componentsById.putIfAbsent(id, new SubsystemManifest.ComponentDto(
              id, typeLocal, bayId, endurance, voltage, null
      ));
    }

    List<SubsystemManifest.PowerFeedDto> feeds = new ArrayList<>();
    StmtIterator feedIt = model.listStatements(null, feedsPowerTo, (org.apache.jena.rdf.model.RDFNode) null);
    while (feedIt.hasNext()) {
      Statement stmt = feedIt.nextStatement();
      if (stmt.getObject().isURIResource()) {
        feeds.add(new SubsystemManifest.PowerFeedDto(
                stmt.getSubject().getLocalName(),
                stmt.getObject().asResource().getLocalName()
        ));
      }
    }

    return new SubsystemManifest.ManifestPayload(
            aircraftId,
            profile,
            bays,
            new ArrayList<>(componentsById.values()),
            feeds
    );
  }
}
