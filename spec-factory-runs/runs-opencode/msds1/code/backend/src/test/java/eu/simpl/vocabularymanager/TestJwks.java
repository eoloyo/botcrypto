package eu.simpl.vocabularymanager;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

final class TestJwks {
  static final String ISSUER = "http://localhost:8193/realms/simpl";
  static final String AUDIENCE = "vocabulary-manager-be";

  private final RSAKey rsa;
  private final HttpServer server;

  private TestJwks(RSAKey rsa, HttpServer server) {
    this.rsa = rsa;
    this.server = server;
  }

  static TestJwks start() {
    try {
      RSAKey rsa = new RSAKeyGenerator(2048).keyID("kid-test").generate();
      String json = new JWKSet(rsa.toPublicJWK()).toString();
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext(
          "/certs",
          exchange -> {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
          });
      server.start();
      return new TestJwks(rsa, server);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  String jwksUri() {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/certs";
  }

  String token(String user, List<String> roles) {
    return token(user, roles, ISSUER, AUDIENCE, 3600);
  }

  String token(
      String user, List<String> roles, String issuer, String audience, long expiresInSeconds) {
    try {
      JWTClaimsSet.Builder claims =
          new JWTClaimsSet.Builder()
              .issuer(issuer)
              .audience(audience)
              .subject(user + "-sub")
              .issueTime(new Date())
              .expirationTime(Date.from(Instant.now().plusSeconds(expiresInSeconds)))
              .claim("email", user + "@example.com")
              .claim("preferred_username", user)
              .claim("realm_access", Map.of("roles", roles));
      SignedJWT jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("kid-test").build(), claims.build());
      jwt.sign(new RSASSASigner(rsa));
      return jwt.serialize();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  void stop() {
    server.stop(0);
  }
}
