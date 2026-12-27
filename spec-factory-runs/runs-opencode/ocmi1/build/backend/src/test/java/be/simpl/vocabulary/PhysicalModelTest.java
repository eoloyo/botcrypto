package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.shacl.ShaclValidator;
import org.apache.jena.shacl.Shapes;
import org.apache.jena.shacl.ValidationReport;
import org.junit.jupiter.api.Test;

class PhysicalModelTest {
  private static final String VM = "urn:vm:";
  private static final String TIME = "2026-01-01T00:00:00Z";
  private static final String HASH =
      "2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae";

  @Test
  void storedDataConformsToEveryShape() {
    Shapes shapes = shapes();
    assertEquals(4, shapes.numRootShapes());
    ValidationReport report = ShaclValidator.get().validate(shapes, storedData().getGraph());
    assertTrue(report.conforms(), report.getModel().toString());
  }

  @Test
  void exportedStoreConforms() {
    String export = System.getProperty("physicalModel.export");
    Path path = export != null && !export.isBlank() ? Path.of(export) : liveExport();
    Dataset dataset = RDFDataMgr.loadDataset(path.toUri().toString());
    assertFalse(dataset.asDatasetGraph().listGraphNodes().hasNext());
    ValidationReport report =
        ShaclValidator.get().validate(shapes(), dataset.getDefaultModel().getGraph());
    assertTrue(report.conforms(), report.getModel().toString());
  }

  @Test
  void invalidStoredValuesAreRejected() {
    Model data = storedData();
    Resource vocabulary = data.getResource(VM + "vocabulary:Health");
    vocabulary.removeAll(property("status"));
    vocabulary.addLiteral(property("status"), "BROKEN");
    Resource version = data.getResource(VM + "version:Health:1");
    version.removeAll(property("contentSha256"));
    version.addLiteral(property("contentSha256"), "not-a-hash");
    ValidationReport report = ShaclValidator.get().validate(shapes(), data.getGraph());
    assertFalse(report.conforms());
    assertTrue(report.getEntries().size() >= 2);
  }

  private static Path liveExport() {
    Path direct = Path.of("docs", "live-model-subset.nq");
    Path fromBackend = Path.of("..", "docs", "live-model-subset.nq");
    Path path = direct.toFile().isFile() ? direct : fromBackend;
    assertTrue(path.toFile().isFile(), path.toAbsolutePath().toString());
    return path;
  }

  private static Shapes shapes() {
    Path direct = Path.of("docs", "physical-model.shacl.ttl");
    Path fromBackend = Path.of("..", "docs", "physical-model.shacl.ttl");
    Path path = direct.toFile().isFile() ? direct : fromBackend;
    assertTrue(path.toFile().isFile(), path.toAbsolutePath().toString());
    return ShaclValidator.get().parse(RDFDataMgr.loadGraph(path.toUri().toString()));
  }

  private static Property property(String name) {
    return ModelFactory.createDefaultModel().createProperty(VM, name);
  }

  private static Model storedData() {
    Model model = ModelFactory.createDefaultModel();
    Resource vocabulary = model.createResource(VM + "vocabulary:Health");
    vocabulary.addProperty(
        model.createProperty("http://www.w3.org/1999/02/22-rdf-syntax-ns#type"),
        model.createResource(VM + "Vocabulary"));
    vocabulary.addLiteral(property("name"), "Health");
    vocabulary.addLiteral(property("nameKey"), "health");
    vocabulary.addLiteral(property("status"), "ACTIVE");
    vocabulary.addLiteral(
        property("latestVersion"),
        model.createTypedLiteral("1", org.apache.jena.datatypes.xsd.XSDDatatype.XSDinteger));
    vocabulary.addLiteral(
        property("latestActiveVersion"),
        model.createTypedLiteral("1", org.apache.jena.datatypes.xsd.XSDDatatype.XSDinteger));
    vocabulary.addLiteral(property("createdBy"), "ga-admin@example.com");
    vocabulary.addLiteral(property("creationDate"), TIME);
    vocabulary.addLiteral(property("lastUpdateDate"), TIME);
    vocabulary.addLiteral(property("referenceKey"), "internal:Health");

    Resource version = model.createResource(VM + "version:Health:1");
    version.addProperty(
        model.createProperty("http://www.w3.org/1999/02/22-rdf-syntax-ns#type"),
        model.createResource(VM + "Version"));
    version.addLiteral(property("vocabularyName"), "Health");
    version.addLiteral(
        property("version"),
        model.createTypedLiteral("1", org.apache.jena.datatypes.xsd.XSDDatatype.XSDinteger));
    version.addLiteral(property("description"), "Initial");
    version.addLiteral(property("changelog"), "Initial version.");
    version.addLiteral(property("status"), "ACTIVE");
    version.addLiteral(property("createdBy"), "ga-admin@example.com");
    version.addLiteral(property("creationDate"), TIME);
    version.addLiteral(property("lastUpdateDate"), TIME);
    version.addLiteral(
        property("content"), "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .");
    version.addLiteral(property("contentSha256"), HASH);
    version.addLiteral(property("referenceKey"), "internal:Health/versions/1");
    version.addLiteral(property("writeReceipt"), "request-1");

    Resource external = model.createResource(VM + "external:External");
    external.addProperty(
        model.createProperty("http://www.w3.org/1999/02/22-rdf-syntax-ns#type"),
        model.createResource(VM + "ExternalVocabulary"));
    external.addLiteral(property("name"), "External");
    external.addLiteral(property("nameKey"), "external");
    external.addLiteral(property("namespaceUri"), "https://example.com/ns#");
    external.addLiteral(property("aliasUrisJson"), "[]");
    external.addLiteral(property("createdBy"), "ga-admin@example.com");
    external.addLiteral(property("creationDate"), TIME);
    external.addLiteral(property("content"), "@prefix ex: <https://example.com/ns#> .");
    external.addLiteral(property("referenceKey"), "external:https://example.com/ns");
    external.addLiteral(property("writeReceipt"), "request-2");

    Resource receipt = model.createResource(VM + "receipt:request-1");
    receipt.addProperty(
        model.createProperty("http://www.w3.org/1999/02/22-rdf-syntax-ns#type"),
        model.createResource(VM + "WriteReceipt"));
    receipt.addLiteral(property("requestId"), "request-1");
    receipt.addLiteral(property("vocabularyName"), "Health");
    receipt.addLiteral(property("creationDate"), TIME);
    return model;
  }
}
