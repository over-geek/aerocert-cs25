package com.aerocert.aerocert_cs25.compliance;

import com.aerocert.aerocert_cs25.config.AeroCertConstants;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.Node;
import org.apache.jena.rdf.model.InfModel;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.rdf.model.StmtIterator;
import org.apache.jena.reasoner.Reasoner;
import org.apache.jena.reasoner.ReasonerRegistry;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.shacl.ShaclValidator;
import org.apache.jena.shacl.Shapes;
import org.apache.jena.shacl.ValidationReport;
import org.apache.jena.shacl.validation.ReportEntry;
import org.apache.jena.sparql.path.P_Link;
import org.apache.jena.sparql.path.Path;
import org.apache.jena.vocabulary.RDFS;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ComplianceEvaluationService {

  public static final String SHAPES_RESOURCE = "shapes/cs25-shapes.ttl";
  public static final String AC_NS = AeroCertConstants.AC_NS;
  public static final String SH_NS = "http://www.w3.org/ns/shacl#";

  public ComplianceVerdict.EvaluationReport evaluateModel(Model dataModel, String profile) {
    Model ontologyModel = RDFDataMgr.loadModel(AeroCertConstants.ONTOLOGY_RESOURCE);
    Model shapesModel = RDFDataMgr.loadModel(SHAPES_RESOURCE);

    // 1. Run OWL/RDFS reasoning to materialize implicit types and inverse/transitive edges
    Reasoner reasoner = ReasonerRegistry.getOWLReasoner().bindSchema(ontologyModel.getGraph());
    InfModel infModel = org.apache.jena.rdf.model.ModelFactory.createInfModel(reasoner, dataModel);

    List<String> inferredClaims = collectInferredClaims(infModel, dataModel, ontologyModel);

    // 2. Validate the inferred graph against SHACL shapes
    Shapes shapes = Shapes.parse(shapesModel.getGraph());
    Graph dataGraph = infModel.getGraph();
    ValidationReport report = ShaclValidator.get().validate(shapes, dataGraph);

    // 3. Group SHACL report entries by ruleCode and map to tri-state verdicts
    Map<String, RuleMeta> ruleCatalog = extractRuleCatalog(shapesModel);
    Map<String, List<ComplianceVerdict.Finding>> findingsByRule = new LinkedHashMap<>();
    for (String code : ruleCatalog.keySet()) {
      findingsByRule.put(code, new ArrayList<>());
    }

    for (ReportEntry entry : report.getEntries()) {
      String ruleCode = resolveRuleCode(shapesModel, entry.source());
      ruleCatalog.putIfAbsent(ruleCode, new RuleMeta(ruleCode, "CS-25", ruleCode));

      Node focus = entry.focusNode();
      String focusIri = (focus != null && focus.isURI())
              ? focus.getURI()
              : (focus != null ? focus.toString() : "");

      Path path = entry.resultPath();
      String pathIri = "";
      if (path != null) {
        if (path instanceof P_Link link && link.getNode() != null && link.getNode().isURI()) {
          pathIri = link.getNode().getURI();
        } else {
          pathIri = path.toString();
        }
      }

      Node constraintComp = entry.sourceConstraintComponent();
      String componentType = "Constraint";
      if (constraintComp != null && constraintComp.isURI()) {
        String uri = constraintComp.getURI();
        int hash = uri.lastIndexOf('#');
        componentType = hash >= 0 ? uri.substring(hash + 1) : uri;
      }

      ComplianceVerdict.Finding finding = new ComplianceVerdict.Finding(
              focusIri,
              localName(focusIri),
              pathIri,
              componentType,
              entry.message()
      );
      findingsByRule.computeIfAbsent(ruleCode, k -> new ArrayList<>()).add(finding);
    }

    List<ComplianceVerdict.RuleEvaluation> ruleEvaluations = new ArrayList<>();
    for (Map.Entry<String, RuleMeta> entry : ruleCatalog.entrySet()) {
      String code = entry.getKey();
      RuleMeta meta = entry.getValue();
      List<ComplianceVerdict.Finding> ruleFindings = findingsByRule.getOrDefault(code, List.of());

      ComplianceVerdict.Status status = determineTriStateStatus(ruleFindings);
      ruleEvaluations.add(new ComplianceVerdict.RuleEvaluation(
              code,
              meta.clauseRef(),
              meta.title(),
              status,
              ruleFindings
      ));
    }

    long satisfied = ruleEvaluations.stream().filter(r -> r.status() == ComplianceVerdict.Status.SATISFIED).count();
    long violated = ruleEvaluations.stream().filter(r -> r.status() == ComplianceVerdict.Status.VIOLATED).count();
    long cannotVerify = ruleEvaluations.stream().filter(r -> r.status() == ComplianceVerdict.Status.CANNOT_VERIFY).count();

    return new ComplianceVerdict.EvaluationReport(
            profile == null || profile.isBlank() ? "EASA-CS25-SUBPART-F" : profile,
            ruleEvaluations.size(),
            satisfied,
            violated,
            cannotVerify,
            inferredClaims,
            ruleEvaluations
    );
  }

  private String resolveRuleCode(Model shapesModel, Node sourceNode) {
    if (sourceNode == null) {
      return "UNMAPPED-RULE";
    }
    Property ruleCodeProp = shapesModel.createProperty(AC_NS + "ruleCode");
    Property shProperty = shapesModel.createProperty(SH_NS + "property");

    Resource targetShape;
    if (sourceNode.isURI()) {
      targetShape = shapesModel.createResource(sourceNode.getURI());
    } else {
      StmtIterator parentIt = shapesModel.listStatements(
              null, shProperty, shapesModel.asRDFNode(sourceNode)
      );
      if (parentIt.hasNext()) {
        targetShape = parentIt.nextStatement().getSubject();
      } else {
        return "UNMAPPED-RULE";
      }
    }

    if (targetShape.hasProperty(ruleCodeProp)) {
      return targetShape.getProperty(ruleCodeProp).getString();
    }
    return "UNMAPPED-RULE";
  }

  private ComplianceVerdict.Status determineTriStateStatus(List<ComplianceVerdict.Finding> findings) {
    if (findings.isEmpty()) {
      return ComplianceVerdict.Status.SATISFIED;
    }
    boolean hasValueViolation = findings.stream()
            .anyMatch(f -> "MinInclusiveConstraintComponent".equals(f.componentType())
                    || "MaxInclusiveConstraintComponent".equals(f.componentType())
                    || "MinExclusiveConstraintComponent".equals(f.componentType())
                    || "MaxExclusiveConstraintComponent".equals(f.componentType()));
    if (hasValueViolation) {
      return ComplianceVerdict.Status.VIOLATED;
    }
    boolean hasMissingEvidence = findings.stream()
            .anyMatch(f -> "MinCountConstraintComponent".equals(f.componentType()));
    if (hasMissingEvidence) {
      return ComplianceVerdict.Status.CANNOT_VERIFY;
    }
    return ComplianceVerdict.Status.VIOLATED;
  }

  private Map<String, RuleMeta> extractRuleCatalog(Model shapesModel) {
    Map<String, RuleMeta> catalog = new LinkedHashMap<>();
    Property ruleCodeProp = shapesModel.createProperty(AC_NS + "ruleCode");

    StmtIterator it = shapesModel.listStatements(null, ruleCodeProp, (org.apache.jena.rdf.model.RDFNode) null);
    while (it.hasNext()) {
      Statement s = it.nextStatement();
      Resource shape = s.getSubject();
      String code = s.getString();
      String clause = getStringProperty(shape, AC_NS + "clauseRef", "CS-25");
      String label = shape.hasProperty(RDFS.label) ? shape.getProperty(RDFS.label).getString() : code;
      catalog.put(code, new RuleMeta(code, clause, label));
    }
    return catalog;
  }

  private String getStringProperty(Resource subject, String propUri, String fallback) {
    Property prop = subject.getModel().createProperty(propUri);
    return subject.hasProperty(prop) ? subject.getProperty(prop).getString() : fallback;
  }

  private List<String> collectInferredClaims(InfModel infModel, Model dataModel, Model ontologyModel) {
    List<String> claims = new ArrayList<>();
    StmtIterator it = infModel.listStatements();
    while (it.hasNext()) {
      Statement stmt = it.nextStatement();
      if (!dataModel.contains(stmt) && !ontologyModel.contains(stmt)) {
        String subj = stmt.getSubject().isURIResource()
                ? localName(stmt.getSubject().getURI())
                : stmt.getSubject().toString();
        String obj = stmt.getObject().isURIResource()
                ? localName(stmt.getObject().asResource().getURI())
                : stmt.getObject().toString();
        claims.add(subj + " --[" + stmt.getPredicate().getLocalName() + "]--> " + obj);
      }
    }
    return claims;
  }

  private String localName(String uri) {
    if (uri == null || uri.isBlank()) return "";
    int idx = Math.max(uri.lastIndexOf('#'), uri.lastIndexOf('/'));
    return idx >= 0 ? uri.substring(idx + 1) : uri;
  }

  private record RuleMeta(String ruleCode, String clauseRef, String title) {}
}