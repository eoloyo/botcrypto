package eu.simpl.vocabulary.security;

import com.nimbusds.jose.jwk.JWKSet;

/** Fetches the realm keys. One implementation fetches over HTTP, tests substitute their own. */
public interface JwksFetcher {

    JWKSet fetch() throws Exception;
}
