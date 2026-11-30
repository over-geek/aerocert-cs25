# AeroCert CS-25

**Semantic Systems Engineering & Certification Verification Workbench for EASA CS-25 / FAA Part 25 (Subpart F)**

AeroCert CS-25 is a full-stack aerospace systems engineering workbench that validates aircraft electrical subsystem architectures against **EASA CS-25 / FAA Part 25 Subpart F** certification rules. Instead of relying on brittle imperative `if/else` checks, it combines **OWL/RDFS ontology reasoning** and **SHACL graph validation** (via Apache Jena) with a high-density, single-screen **React + TypeScript engineering IDE** for live architecture editing and compliance verification.

---

## Key Capabilities

* **Hybrid OWL/RDFS + SHACL Compliance Engine:**
  * Materializes implicit class hierarchies (`EmergencyBus` $\sqsubseteq$ `EssentialBus` $\sqsubseteq$ `ElectricalBus`), inverse properties (`feedsPowerTo` $\leftrightarrow$ `fedByPower`), and transitive power paths using Apache Jena's OWL reasoner.
  * Validates structural and quantitative certification constraints (`CS 25.1309`, `CS 25.1351(d)`, `CS 25.1355`) using W3C SHACL shapes.
* **Tri-State Certification Verdicts:**
  * **`SATISFIED`**: All structural and quantitative constraints pass on the inferred graph.
  * **`VIOLATED`**: An explicit engineering value or structural rule fails (e.g., emergency battery endurance $< 30\text{ min}$).
  * **`CANNOT_VERIFY`**: Required certification evidence is absent from the subsystem graph (distinguishing missing evidence from outright design failures).
* **Live Architecture Mutation & Re-Evaluation:**
  * Upload JSON subsystem manifests into isolated verification sessions.
  * Patch component attributes (bay assignments, battery endurance, rated voltage) and mutate power feeds (`feedsPowerTo`) in real time with immediate graph re-materialization and verdict updates.
* **Desktop-Style Engineering IDE (`100vh` Workbench):**
  * Zero-page-reload, resizable split-pane layout inspired by MBSE and CAD verification tools.
  * Bay-grouped installation schematic with role-ordered blocks (`Generator`/`Battery` $\rightarrow$ `ElectricalBus` $\rightarrow$ `FlightControlComputer`), orthogonal power-feed routing, unassigned-component detection, OWL inference claim inspection, and clickable findings that highlight offending nodes.

---

## Architecture Overview

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                    React + TypeScript IDE Workbench                     │
│  • Schematic & Bays View (SVG Power Feeds + Node Highlighting)          │
│  • Tri-State Verification Matrix & OWL Inference Inspector              │
│  • Pinned Node & Feed Editor + JSON / RDF Turtle Preview                │
└────────────────────────────────────┬────────────────────────────────────┘
                                     │ REST / JSON (/api/v1)
┌────────────────────────────────────▼────────────────────────────────────┐
│                    Spring Boot 3.4 Verification API                     │
│  • ManifestController & ComplianceController                            │
│  • ManifestSessionService (Isolated In-Memory Verification Sessions)    │
│  • ManifestGraphMapper (JSON DTO <-> Apache Jena RDF Model)             │
└────────────────────────────────────┬────────────────────────────────────┘
                                     │
┌────────────────────────────────────▼────────────────────────────────────┐
│                Apache Jena Semantic Reasoning & SHACL                   │
│  • TBox Ontology: src/main/resources/ontology/cs25-core.ttl             │
│  • SHACL Shapes:  src/main/resources/shapes/cs25-shapes.ttl             │
│  • OWL Reasoner (InfModel) + ShaclValidator -> Tri-State Report         │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## Tech Stack

### Backend
* **Java 25** & **Spring Boot 3.4.3**
* **Apache Jena 6.3.0** (`jena-core`, `jena-arq`, `jena-shacl`)
* **JUnit 5** for semantic reasoning & compliance rule verification

### Frontend
* **React** & **TypeScript** (Vite)
* **Oxlint** + `tsc` for fast static analysis and type checking
* Custom `100vh` dockable/resizable engineering workbench CSS

---

## Getting Started

### Prerequisites
* **Java JDK 25**
* **Maven 3.9+** (or included `./mvnw` wrapper)
* **Node.js 20+** and **npm**

### 1. Run the Spring Boot Backend
```bash
# From the backend root directory
./mvnw spring-boot:run
```
The API server starts on `http://localhost:8080`.

### 2. Run the React + TypeScript Frontend
```bash
# From the frontend directory (e.g., aerocert-ui)
npm install
npm run dev
```
Open `http://localhost:5173` in your browser, paste or upload a subsystem manifest JSON, and click **Upload & Verify**.

---

## REST API Reference

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/manifests` | Upload a JSON subsystem manifest, create a new session (`man-...`), and return the initial compliance report. |
| `GET` | `/api/v1/manifests/{manifestId}` | Retrieve the current manifest state and compliance evaluation report for a session. |
| `PATCH` | `/api/v1/manifests/{manifestId}/components/{componentId}` | Update a component's bay assignment, endurance minutes, or rated voltage and re-evaluate. |
| `POST` | `/api/v1/manifests/{manifestId}/feeds` | Add or remove a `feedsPowerTo` edge between two components and re-evaluate. |
| `POST` | `/api/v1/compliance/evaluate/{manifestId}` | Re-run OWL reasoning and SHACL validation on an active manifest session. |
| `GET` | `/api/v1/compliance/evaluate/{manifestId}` | Fetch only the latest tri-state `EvaluationReport` for a session. |

---

## Sample Manifest Payload

```json
{
  "aircraftId": "AC-02",
  "profile": "EASA-CS25-SUBPART-F",
  "bays": [
    { "id": "BAY-FWD-L", "label": "Forward Left Avionics/Power Bay" },
    { "id": "BAY-FWD-R", "label": "Forward Right Electrical Bay" }
  ],
  "components": [
    { "id": "GEN-1", "type": "Generator", "bayId": "BAY-FWD-R", "enduranceMinutes": null, "ratedVoltage": 115, "dalLevel": "DAL_A" },
    { "id": "ESS-BUS-1", "type": "EssentialBus", "bayId": "BAY-FWD-R", "enduranceMinutes": null, "ratedVoltage": 115, "dalLevel": "DAL_A" },
    { "id": "BAT-1", "type": "Battery", "bayId": "BAY-FWD-L", "enduranceMinutes": 15, "ratedVoltage": 28, "dalLevel": "DAL_B" },
    { "id": "BAT-2", "type": "Battery", "bayId": "BAY-FWD-L", "enduranceMinutes": null, "ratedVoltage": 28, "dalLevel": "DAL_B" },
    { "id": "EMER-BUS-1", "type": "EmergencyBus", "bayId": "BAY-FWD-L", "enduranceMinutes": null, "ratedVoltage": 28, "dalLevel": "DAL_A" },
    { "id": "FCC-1", "type": "FlightControlComputer", "bayId": null, "enduranceMinutes": null, "ratedVoltage": 28, "dalLevel": "DAL_A" }
  ],
  "powerFeeds": [
    { "fromComponentId": "GEN-1", "toComponentId": "ESS-BUS-1" },
    { "fromComponentId": "BAT-1", "toComponentId": "EMER-BUS-1" },
    { "fromComponentId": "BAT-2", "toComponentId": "EMER-BUS-1" }
  ]
}
```

---

## Project Structure

```text
├── src/main/java/com/aerocert/aerocert_cs25/
│   ├── compliance/        # SHACL + OWL evaluation engine & tri-state verdict DTOs
│   ├── config/            # Shared ontology/shape constants & CORS configuration
│   └── manifest/          # JSON <-> RDF graph mapper, session store, and REST controllers
├── src/main/resources/
│   ├── ontology/          # cs25-core.ttl (OWL/RDFS domain ontology)
│   └── shapes/            # cs25-shapes.ttl (SHACL certification constraints)
└── src/test/              # Automated compliance & reasoning tests
```

---

## Roadmap

* [ ] Add physical bay-isolation (`ac:isolatedFrom`) and Software Design Assurance (`DAL_A`–`DAL_E`) SHACL rules
* [ ] Add native Turtle (`.ttl`) manifest import and materialized graph export endpoints
* [ ] Support multi-profile certification rule sets (EASA CS-25 vs. FAA 14 CFR Part 25 deltas)