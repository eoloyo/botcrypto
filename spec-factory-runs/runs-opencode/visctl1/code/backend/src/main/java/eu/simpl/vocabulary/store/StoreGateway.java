package eu.simpl.vocabulary.store;

import java.time.Duration;
import java.util.List;

/** The transport to the RDF store. One implementation talks HTTP to Fuseki, tests substitute their own. */
public interface StoreGateway {

    List<Row> query(String sparql, Duration timeout);

    boolean ask(String sparql, Duration timeout);

    void update(String sparql, Duration timeout);

    /** Graph Store protocol POST: adds the Turtle triples to the named graph. Used to stage large
     *  content literals, which the SPARQL endpoint parses too slowly (D44 timeouts). */
    void postGraph(String graphIri, String turtle, Duration timeout);
}
