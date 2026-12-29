package eu.simpl.vocabulary.store;

import java.util.Map;
import java.util.Set;

/** One solution row of a SPARQL SELECT, as lexical values plus the variables that are IRIs. */
public record Row(Map<String, String> values, Set<String> iriVars) {

    public String get(String var) {
        return values.get(var);
    }

    public boolean isIri(String var) {
        return iriVars.contains(var);
    }
}
